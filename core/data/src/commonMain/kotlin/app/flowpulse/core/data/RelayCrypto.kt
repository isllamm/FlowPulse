package app.flowpulse.core.data

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * End-to-end cryptography for the stateless push relay (plan §8, §9):
 * - Key agreement: RFC 7748 X25519 (constant-time Montgomery ladder over GF(2^255 - 19))
 * - Key derivation: RFC 5869 HKDF-SHA256 (domain-separated with salt = SHA-256(phonePub || cliPub))
 * - Authenticated encryption: RFC 8439 ChaCha20-Poly1305 (96-bit nonce, 128-bit tag, AAD = deviceToken)
 *
 * Interoperates byte-for-byte with Node.js `node:crypto` in `flowpulse-cli`.
 */
@OptIn(ExperimentalEncodingApi::class)
public object RelayCrypto {
    private val HKDF_INFO = "flowpulse-e2e-v1".encodeToByteArray()
    private val BASE_POINT = ByteArray(32).apply { this[0] = 9 }

    public data class KeyPair(val privateKey: ByteArray, val publicKey: ByteArray)
    public data class SealedBox(val nonceB64: String, val ciphertextB64: String)

    public fun generateKeyPair(): KeyPair {
        val priv = secureRandomBytes(32)
        val pub = x25519(priv, BASE_POINT)
        return KeyPair(priv, pub)
    }

    public fun publicKeyFromPrivate(privateKey: ByteArray): ByteArray = x25519(privateKey, BASE_POINT)

    public fun deriveSymmetricKey(
        myPrivateKey: ByteArray,
        peerPublicKey: ByteArray,
        phonePublicKey: ByteArray,
        cliPublicKey: ByteArray,
    ): ByteArray {
        val shared = x25519(myPrivateKey, peerPublicKey)
        // Reject all-zero low-order shared secret per RFC 7748 §6.1.
        var nonZero = 0
        for (b in shared) nonZero = nonZero or (b.toInt() and 0xff)
        require(nonZero != 0) { "Invalid low-order X25519 public key" }

        val salt = sha256(phonePublicKey + cliPublicKey)
        return hkdfSha256(ikm = shared, salt = salt, info = HKDF_INFO, length = 32)
    }

    public fun seal(key: ByteArray, plaintext: ByteArray, aad: ByteArray): SealedBox {
        val nonce = secureRandomBytes(12)
        val sealed = chacha20Poly1305Encrypt(key, nonce, plaintext, aad)
        return SealedBox(toBase64Url(nonce), toBase64Url(sealed))
    }

    public fun open(key: ByteArray, nonceB64: String, ciphertextB64: String, aad: ByteArray): ByteArray? =
        runCatching {
            val nonce = fromBase64Url(nonceB64)
            val sealed = fromBase64Url(ciphertextB64)
            chacha20Poly1305Decrypt(key, nonce, sealed, aad)
        }.getOrNull()

    public fun toBase64Url(bytes: ByteArray): String =
        Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(bytes)

    public fun fromBase64Url(text: String): ByteArray =
        Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(text)

    // -------------------------------------------------------------------------
    // RFC 7748 §5: X25519 scalar multiplication (16x16-bit limbs, constant-time)
    // -------------------------------------------------------------------------

    internal fun x25519(scalar: ByteArray, uCoord: ByteArray): ByteArray {
        require(scalar.size == 32 && uCoord.size == 32)
        val k = scalar.copyOf()
        k[0] = (k[0].toInt() and 248).toByte()
        k[31] = ((k[31].toInt() and 127) or 64).toByte()

        val uBytes = uCoord.copyOf()
        uBytes[31] = (uBytes[31].toInt() and 127).toByte()

        val x1 = unpack25519(uBytes)
        val x2 = LongArray(16).apply { this[0] = 1L }
        val z2 = LongArray(16)
        val x3 = x1.copyOf()
        val z3 = LongArray(16).apply { this[0] = 1L }

        val a = LongArray(16); val aa = LongArray(16); val b = LongArray(16); val bb = LongArray(16)
        val e = LongArray(16); val c = LongArray(16); val d = LongArray(16)
        val da = LongArray(16); val cb = LongArray(16); val t1 = LongArray(16)
        val a24 = LongArray(16).apply { this[0] = 0xDB41L; this[1] = 1L } // 121665

        var swap = 0L
        for (pos in 254 downTo 0) {
            val kt = ((k[pos ushr 3].toInt() ushr (pos and 7)) and 1).toLong()
            swap = swap xor kt
            cswap(x2, x3, swap)
            cswap(z2, z3, swap)
            swap = kt

            feAdd(a, x2, z2)
            feSq(aa, a)
            feSub(b, x2, z2)
            feSq(bb, b)
            feSub(e, aa, bb)
            feAdd(c, x3, z3)
            feSub(d, x3, z3)
            feMul(da, d, a)
            feMul(cb, c, b)
            feAdd(t1, da, cb)
            feSq(x3, t1)
            feSub(t1, da, cb)
            feSq(t1, t1)
            feMul(z3, x1, t1)
            feMul(x2, aa, bb)
            feMul(t1, a24, e)
            feAdd(t1, aa, t1)
            feMul(z2, e, t1)
        }
        cswap(x2, x3, swap)
        cswap(z2, z3, swap)

        feInv(z2, z2)
        feMul(x2, x2, z2)
        return pack25519(x2)
    }

    private fun unpack25519(n: ByteArray): LongArray = LongArray(16) { i ->
        ((n[2 * i].toInt() and 0xff) or ((n[2 * i + 1].toInt() and 0xff) shl 8)).toLong()
    }

    private fun pack25519(n: LongArray): ByteArray {
        val t = n.copyOf()
        carry25519(t); carry25519(t); carry25519(t)
        val m = LongArray(16)
        repeat(2) {
            m[0] = t[0] - 0xffedL
            for (i in 1..14) {
                m[i] = t[i] - 0xffffL - ((m[i - 1] shr 16) and 1L)
                m[i - 1] = m[i - 1] and 0xffffL
            }
            m[15] = t[15] - 0x7fffL - ((m[14] shr 16) and 1L)
            val borrow = (m[15] shr 16) and 1L
            m[14] = m[14] and 0xffffL
            cswap(t, m, 1L - borrow)
        }
        val out = ByteArray(32)
        for (i in 0..15) {
            out[2 * i] = (t[i] and 0xffL).toByte()
            out[2 * i + 1] = ((t[i] ushr 8) and 0xffL).toByte()
        }
        return out
    }

    private fun carry25519(o: LongArray) {
        for (i in 0..15) {
            o[i] += 1L shl 16
            val c = o[i] shr 16
            if (i < 15) o[i + 1] += c - 1L else o[0] += 38L * (c - 1L)
            o[i] -= c shl 16
        }
    }

    private fun cswap(p: LongArray, q: LongArray, b: Long) {
        val mask = -(b and 1L)
        for (i in 0..15) {
            val t = mask and (p[i] xor q[i])
            p[i] = p[i] xor t
            q[i] = q[i] xor t
        }
    }

    private fun feAdd(o: LongArray, a: LongArray, b: LongArray) {
        for (i in 0..15) o[i] = a[i] + b[i]
    }

    private fun feSub(o: LongArray, a: LongArray, b: LongArray) {
        for (i in 0..15) o[i] = a[i] - b[i]
    }

    private fun feMul(o: LongArray, a: LongArray, b: LongArray) {
        val t = LongArray(31)
        for (i in 0..15) {
            val ai = a[i]
            for (j in 0..15) t[i + j] += ai * b[j]
        }
        for (i in 0..14) t[i] += 38L * t[i + 16]
        for (i in 0..15) o[i] = t[i]
        carry25519(o)
        carry25519(o)
    }

    private fun feSq(o: LongArray, a: LongArray) = feMul(o, a, a)

    private fun feInv(o: LongArray, input: LongArray) {
        val c = input.copyOf()
        for (a in 253 downTo 0) {
            feSq(c, c)
            if (a != 2 && a != 4) feMul(c, c, input)
        }
        for (i in 0..15) o[i] = c[i]
    }

    // -------------------------------------------------------------------------
    // RFC 8439: ChaCha20-Poly1305 AEAD
    // -------------------------------------------------------------------------

    internal fun chacha20Poly1305Encrypt(
        key: ByteArray,
        nonce: ByteArray,
        plaintext: ByteArray,
        aad: ByteArray,
    ): ByteArray {
        require(key.size == 32 && nonce.size == 12)
        val otk = chacha20Block(key, 0, nonce).copyOfRange(0, 32)
        val ciphertext = chacha20Xor(key, 1, nonce, plaintext)
        val tag = poly1305Mac(otk, buildAeadMacData(aad, ciphertext))
        return ciphertext + tag
    }

    internal fun chacha20Poly1305Decrypt(
        key: ByteArray,
        nonce: ByteArray,
        sealed: ByteArray,
        aad: ByteArray,
    ): ByteArray? {
        if (key.size != 32 || nonce.size != 12 || sealed.size < 16) return null
        val ctLen = sealed.size - 16
        val ciphertext = sealed.copyOfRange(0, ctLen)
        val receivedTag = sealed.copyOfRange(ctLen, sealed.size)
        val otk = chacha20Block(key, 0, nonce).copyOfRange(0, 32)
        val expectedTag = poly1305Mac(otk, buildAeadMacData(aad, ciphertext))
        var diff = 0
        for (i in 0 until 16) diff = diff or (receivedTag[i].toInt() xor expectedTag[i].toInt())
        if (diff != 0) return null
        return chacha20Xor(key, 1, nonce, ciphertext)
    }

    private fun buildAeadMacData(aad: ByteArray, ciphertext: ByteArray): ByteArray {
        val aadPad = (16 - (aad.size % 16)) % 16
        val ctPad = (16 - (ciphertext.size % 16)) % 16
        val out = ByteArray(aad.size + aadPad + ciphertext.size + ctPad + 16)
        aad.copyInto(out, 0)
        val ctOffset = aad.size + aadPad
        ciphertext.copyInto(out, ctOffset)
        val lenOffset = ctOffset + ciphertext.size + ctPad
        putLe64(out, lenOffset, aad.size.toLong())
        putLe64(out, lenOffset + 8, ciphertext.size.toLong())
        return out
    }

    private fun chacha20Xor(key: ByteArray, initialCounter: Int, nonce: ByteArray, input: ByteArray): ByteArray {
        val out = ByteArray(input.size)
        var offset = 0
        var counter = initialCounter
        while (offset < input.size) {
            val stream = chacha20Block(key, counter++, nonce)
            val take = minOf(64, input.size - offset)
            for (i in 0 until take) {
                out[offset + i] = (input[offset + i].toInt() xor stream[i].toInt()).toByte()
            }
            offset += take
        }
        return out
    }

    private fun chacha20Block(key: ByteArray, counter: Int, nonce: ByteArray): ByteArray {
        val state = IntArray(16)
        state[0] = 0x61707865
        state[1] = 0x3320646e
        state[2] = 0x79622d32
        state[3] = 0x6b206574
        for (i in 0 until 8) state[4 + i] = le32(key, i * 4)
        state[12] = counter
        for (i in 0 until 3) state[13 + i] = le32(nonce, i * 4)

        val w = state.copyOf()
        repeat(10) {
            quarterRound(w, 0, 4, 8, 12)
            quarterRound(w, 1, 5, 9, 13)
            quarterRound(w, 2, 6, 10, 14)
            quarterRound(w, 3, 7, 11, 15)
            quarterRound(w, 0, 5, 10, 15)
            quarterRound(w, 1, 6, 11, 12)
            quarterRound(w, 2, 7, 8, 13)
            quarterRound(w, 3, 4, 9, 14)
        }
        val out = ByteArray(64)
        for (i in 0 until 16) putLe32(out, i * 4, w[i] + state[i])
        return out
    }

    private fun quarterRound(s: IntArray, a: Int, b: Int, c: Int, d: Int) {
        s[a] += s[b]; s[d] = (s[d] xor s[a]).rotateLeft(16)
        s[c] += s[d]; s[b] = (s[b] xor s[c]).rotateLeft(12)
        s[a] += s[b]; s[d] = (s[d] xor s[a]).rotateLeft(8)
        s[c] += s[d]; s[b] = (s[b] xor s[c]).rotateLeft(7)
    }

    /** Poly1305 one-time authenticator (5x26-bit donna limbs, constant-time). */
    private fun poly1305Mac(otk: ByteArray, msg: ByteArray): ByteArray {
        val r0 = (le32(otk, 0).toLong() and 0xffffffffL) and 0x3ffffffL
        val r1 = ((le32(otk, 3).toLong() and 0xffffffffL) ushr 2) and 0x3ffff03L
        val r2 = ((le32(otk, 6).toLong() and 0xffffffffL) ushr 4) and 0x3ffc0ffL
        val r3 = ((le32(otk, 9).toLong() and 0xffffffffL) ushr 6) and 0x3f03fffL
        val r4 = ((le32(otk, 12).toLong() and 0xffffffffL) ushr 8) and 0x00fffffL

        val s1 = r1 * 5L; val s2 = r2 * 5L; val s3 = r3 * 5L; val s4 = r4 * 5L

        var h0 = 0L; var h1 = 0L; var h2 = 0L; var h3 = 0L; var h4 = 0L
        var offset = 0
        while (offset < msg.size) {
            val take = minOf(16, msg.size - offset)
            val block = ByteArray(17)
            msg.copyInto(block, 0, offset, offset + take)
            block[take] = 1
            val t0 = le32(block, 0).toLong() and 0xffffffffL
            val t1 = le32(block, 3).toLong() and 0xffffffffL
            val t2 = le32(block, 6).toLong() and 0xffffffffL
            val t3 = le32(block, 9).toLong() and 0xffffffffL
            val t4 = (le32(block, 12).toLong() and 0xffffffffL) or ((block[16].toLong() and 0xffL) shl 32)

            h0 += t0 and 0x3ffffffL
            h1 += (t1 ushr 2) and 0x3ffffffL
            h2 += (t2 ushr 4) and 0x3ffffffL
            h3 += (t3 ushr 6) and 0x3ffffffL
            h4 += t4 ushr 8

            val d0 = h0 * r0 + h1 * s4 + h2 * s3 + h3 * s2 + h4 * s1
            var d1 = h0 * r1 + h1 * r0 + h2 * s4 + h3 * s3 + h4 * s2
            var d2 = h0 * r2 + h1 * r1 + h2 * r0 + h3 * s4 + h4 * s3
            var d3 = h0 * r3 + h1 * r2 + h2 * r1 + h3 * r0 + h4 * s4
            var d4 = h0 * r4 + h1 * r3 + h2 * r2 + h3 * r1 + h4 * r0

            var c = d0 ushr 26; h0 = d0 and 0x3ffffffL; d1 += c
            c = d1 ushr 26; h1 = d1 and 0x3ffffffL; d2 += c
            c = d2 ushr 26; h2 = d2 and 0x3ffffffL; d3 += c
            c = d3 ushr 26; h3 = d3 and 0x3ffffffL; d4 += c
            c = d4 ushr 26; h4 = d4 and 0x3ffffffL; h0 += c * 5L
            c = h0 ushr 26; h0 = h0 and 0x3ffffffL; h1 += c

            offset += take
        }

        var c = h1 ushr 26; h1 = h1 and 0x3ffffffL; h2 += c
        c = h2 ushr 26; h2 = h2 and 0x3ffffffL; h3 += c
        c = h3 ushr 26; h3 = h3 and 0x3ffffffL; h4 += c
        c = h4 ushr 26; h4 = h4 and 0x3ffffffL; h0 += c * 5L
        c = h0 ushr 26; h0 = h0 and 0x3ffffffL; h1 += c

        var g0 = h0 + 5L; c = g0 ushr 26; g0 = g0 and 0x3ffffffL
        var g1 = h1 + c; c = g1 ushr 26; g1 = g1 and 0x3ffffffL
        var g2 = h2 + c; c = g2 ushr 26; g2 = g2 and 0x3ffffffL
        var g3 = h3 + c; c = g3 ushr 26; g3 = g3 and 0x3ffffffL
        var g4 = h4 + c - (1L shl 26)

        val mask = (g4 ushr 63) - 1L
        g0 = g0 and mask; g1 = g1 and mask; g2 = g2 and mask; g3 = g3 and mask; g4 = g4 and mask
        val nmask = mask.inv()
        h0 = (h0 and nmask) or g0
        h1 = (h1 and nmask) or g1
        h2 = (h2 and nmask) or g2
        h3 = (h3 and nmask) or g3
        h4 = (h4 and nmask) or g4

        var f0 = ((h0 or (h1 shl 26)) and 0xffffffffL) + (le32(otk, 16).toLong() and 0xffffffffL)
        var f1 = (((h1 ushr 6) or (h2 shl 20)) and 0xffffffffL) + (le32(otk, 20).toLong() and 0xffffffffL)
        var f2 = (((h2 ushr 12) or (h3 shl 14)) and 0xffffffffL) + (le32(otk, 24).toLong() and 0xffffffffL)
        var f3 = (((h3 ushr 18) or (h4 shl 8)) and 0xffffffffL) + (le32(otk, 28).toLong() and 0xffffffffL)

        f1 += f0 ushr 32; f0 = f0 and 0xffffffffL
        f2 += f1 ushr 32; f1 = f1 and 0xffffffffL
        f3 += f2 ushr 32; f2 = f2 and 0xffffffffL
        f3 = f3 and 0xffffffffL

        val tag = ByteArray(16)
        putLe32(tag, 0, f0.toInt())
        putLe32(tag, 4, f1.toInt())
        putLe32(tag, 8, f2.toInt())
        putLe32(tag, 12, f3.toInt())
        return tag
    }

    // -------------------------------------------------------------------------
    // FIPS 180-4 SHA-256 + RFC 2104 HMAC + RFC 5869 HKDF
    // -------------------------------------------------------------------------

    private val SHA256_K = intArrayOf(
        0x428a2f98, 0x71374491, -0x4a3f0431, -0x164a245b, 0x3956c25b, 0x59f111f1, -0x6dc07d5c, -0x54e3a12b,
        -0x27f85568, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, -0x7f214e02, -0x6423f959, -0x3e640e8c,
        -0x1b64963f, -0x1041b87a, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
        -0x67c1aeae, -0x57ce3993, -0x4ffcd838, -0x40a68039, -0x391ff40d, -0x2a586eb9, 0x06ca6351, 0x14292967,
        0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, -0x7e3d36d2, -0x6d8dd37b,
        -0x5d40175f, -0x57e599b5, -0x3db47490, -0x3893ae5d, -0x2e6d17e7, -0x2966f9dc, -0x0bf1ca7b, 0x106aa070,
        0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
        0x748f82ee, 0x78a5636f, -0x7b3787ec, -0x7338fdf8, -0x6f410006, -0x5baf9315, -0x41065c09, -0x398e870e,
    )

    public fun sha256(data: ByteArray): ByteArray {
        var h0 = 0x6a09e667; var h1 = -0x4498517b; var h2 = 0x3c6ef372; var h3 = -0x5ab00ac6
        var h4 = 0x510e527f; var h5 = -0x64fa9774; var h6 = 0x1f83d9ab; var h7 = 0x5be0cd19

        val bitLen = data.size.toLong() * 8L
        val padLen = ((56 - (data.size + 1) % 64) + 64) % 64
        val padded = ByteArray(data.size + 1 + padLen + 8)
        data.copyInto(padded, 0)
        padded[data.size] = 0x80.toByte()
        for (i in 0 until 8) {
            padded[padded.size - 1 - i] = ((bitLen ushr (i * 8)) and 0xffL).toByte()
        }

        val w = IntArray(64)
        var offset = 0
        while (offset < padded.size) {
            for (i in 0 until 16) w[i] = be32(padded, offset + i * 4)
            for (i in 16 until 64) {
                val s0 = w[i - 15].rotateRight(7) xor w[i - 15].rotateRight(18) xor (w[i - 15] ushr 3)
                val s1 = w[i - 2].rotateRight(17) xor w[i - 2].rotateRight(19) xor (w[i - 2] ushr 10)
                w[i] = w[i - 16] + s0 + w[i - 7] + s1
            }
            var a = h0; var b = h1; var c = h2; var d = h3
            var e = h4; var f = h5; var g = h6; var h = h7
            for (i in 0 until 64) {
                val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
                val ch = (e and f) xor (e.inv() and g)
                val temp1 = h + s1 + ch + SHA256_K[i] + w[i]
                val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
                val maj = (a and b) xor (a and c) xor (b and c)
                val temp2 = s0 + maj
                h = g; g = f; f = e; e = d + temp1; d = c; c = b; b = a; a = temp1 + temp2
            }
            h0 += a; h1 += b; h2 += c; h3 += d
            h4 += e; h5 += f; h6 += g; h7 += h
            offset += 64
        }

        val out = ByteArray(32)
        putBe32(out, 0, h0); putBe32(out, 4, h1); putBe32(out, 8, h2); putBe32(out, 12, h3)
        putBe32(out, 16, h4); putBe32(out, 20, h5); putBe32(out, 24, h6); putBe32(out, 28, h7)
        return out
    }

    internal fun hmacSha256(key: ByteArray, message: ByteArray): ByteArray {
        val k = if (key.size > 64) sha256(key) else key
        val ipad = ByteArray(64) { i -> ((if (i < k.size) k[i].toInt() else 0) xor 0x36).toByte() }
        val opad = ByteArray(64) { i -> ((if (i < k.size) k[i].toInt() else 0) xor 0x5c).toByte() }
        return sha256(opad + sha256(ipad + message))
    }

    internal fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val actualSalt = if (salt.isEmpty()) ByteArray(32) else salt
        val prk = hmacSha256(actualSalt, ikm)
        val out = ByteArray(length)
        var t = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            t = hmacSha256(prk, t + info + byteArrayOf(counter.toByte()))
            val take = minOf(t.size, length - offset)
            t.copyInto(out, offset, 0, take)
            offset += take
            counter++
        }
        return out
    }

    private fun le32(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xff) or
            ((b[o + 1].toInt() and 0xff) shl 8) or
            ((b[o + 2].toInt() and 0xff) shl 16) or
            ((b[o + 3].toInt() and 0xff) shl 24)

    private fun putLe32(b: ByteArray, o: Int, v: Int) {
        b[o] = (v and 0xff).toByte()
        b[o + 1] = ((v ushr 8) and 0xff).toByte()
        b[o + 2] = ((v ushr 16) and 0xff).toByte()
        b[o + 3] = ((v ushr 24) and 0xff).toByte()
    }

    private fun putLe64(b: ByteArray, o: Int, v: Long) {
        putLe32(b, o, v.toInt())
        putLe32(b, o + 4, (v ushr 32).toInt())
    }

    private fun be32(b: ByteArray, o: Int): Int =
        ((b[o].toInt() and 0xff) shl 24) or
            ((b[o + 1].toInt() and 0xff) shl 16) or
            ((b[o + 2].toInt() and 0xff) shl 8) or
            (b[o + 3].toInt() and 0xff)

    private fun putBe32(b: ByteArray, o: Int, v: Int) {
        b[o] = ((v ushr 24) and 0xff).toByte()
        b[o + 1] = ((v ushr 16) and 0xff).toByte()
        b[o + 2] = ((v ushr 8) and 0xff).toByte()
        b[o + 3] = (v and 0xff).toByte()
    }
}
