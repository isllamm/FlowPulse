package app.flowpulse.core.data

import io.kotest.matchers.shouldBe
import kotlin.test.Test

class RelayCryptoTest {
    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.replace(" ", "").replace("\n", "")
        return ByteArray(clean.length / 2) { i -> clean.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }

    private fun bytesToHex(bytes: ByteArray): String =
        bytes.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    @Test fun `RFC 7748 section 6_1 X25519 DH key exchange vector`() {
        val alicePriv = hexToBytes("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")
        val expectedAlicePub = "8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a"
        val bobPriv = hexToBytes("5dab087e624a8a4b79e17f8b83800ee66f3bb1292618b6fd1c2f8b27ff88e0eb")
        val expectedBobPub = "de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f"
        val expectedShared = "4a5d9d5ba4ce2de1728e3bf480350f25e07e21c947d19e3376f09b3c1e161742"

        val alicePub = RelayCrypto.publicKeyFromPrivate(alicePriv)
        val bobPub = RelayCrypto.publicKeyFromPrivate(bobPriv)
        bytesToHex(alicePub) shouldBe expectedAlicePub
        bytesToHex(bobPub) shouldBe expectedBobPub

        bytesToHex(RelayCrypto.x25519(alicePriv, bobPub)) shouldBe expectedShared
        bytesToHex(RelayCrypto.x25519(bobPriv, alicePub)) shouldBe expectedShared
    }

    @Test fun `RFC 8439 section 2_8_2 ChaCha20-Poly1305 AEAD vector and tamper rejection`() {
        val key = hexToBytes(
            "808182838485868788898a8b8c8d8e8f909192939495969798999a9b9c9d9e9f",
        )
        val nonce = hexToBytes("070000004041424344454647")
        val aad = hexToBytes("50515253c0c1c2c3c4c5c6c7")
        val plaintext =
            "Ladies and Gentlemen of the class of '99: If I could offer you only one tip for the future, sunscreen would be it."
                .encodeToByteArray()

        val expectedCt =
            "d31a8d34648e60db7b86afbc53ef7ec2a4aded51296e08fea9e2b5a736ee62d6" +
                "3dbea45e8ca9671282fafb69da92728b1a71de0a9e060b2905d6a5b67ecd3b36" +
                "92ddbd7f2d778b8c9803aee328091b58fab324e4fad675945585808b4831d7bc" +
                "3ff4def08e4b7a9de576d26586cec64b6116"
        val expectedTag = "1ae10b594f09e26a7e902ecbd0600691"

        val sealed = RelayCrypto.chacha20Poly1305Encrypt(key, nonce, plaintext, aad)
        bytesToHex(sealed) shouldBe (expectedCt + expectedTag)

        val opened = RelayCrypto.chacha20Poly1305Decrypt(key, nonce, sealed, aad)
        opened?.decodeToString() shouldBe plaintext.decodeToString()

        // Tampering with ciphertext or AAD must fail authentication
        val tampered = sealed.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }
        RelayCrypto.chacha20Poly1305Decrypt(key, nonce, tampered, aad) shouldBe null
        RelayCrypto.chacha20Poly1305Decrypt(key, nonce, sealed, "wrong-aad".encodeToByteArray()) shouldBe null
    }

    @Test fun `end-to-end key derivation and seal-open round-trip`() {
        val phone = RelayCrypto.generateKeyPair()
        val cli = RelayCrypto.generateKeyPair()
        val phoneKey = RelayCrypto.deriveSymmetricKey(phone.privateKey, cli.publicKey, phone.publicKey, cli.publicKey)
        val cliKey = RelayCrypto.deriveSymmetricKey(cli.privateKey, phone.publicKey, phone.publicKey, cli.publicKey)
        bytesToHex(phoneKey) shouldBe bytesToHex(cliKey)

        val aad = "tok_test_123".encodeToByteArray()
        val box = RelayCrypto.seal(cliKey, """{"type":"commit","atEpochMs":1730000000000}""".encodeToByteArray(), aad)
        val decrypted = RelayCrypto.open(phoneKey, box.nonceB64, box.ciphertextB64, aad)
        decrypted?.decodeToString() shouldBe """{"type":"commit","atEpochMs":1730000000000}"""
    }
}
