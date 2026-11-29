package app.flowpulse.core.data

import io.kotest.matchers.shouldBe
import java.io.File
import kotlin.test.Test

class CliInteropTest {
    @Test fun `Node flowpulse-cli X25519 + HKDF + ChaCha20-Poly1305 interoperates byte-for-byte with Kotlin RelayCrypto`() {
        val nodeCheck = runCatching { ProcessBuilder("node", "-v").start().waitFor() }.getOrNull()
        if (nodeCheck != 0) return // skip only if node is unavailable

        // Locate repo root cli/lib/crypto.mjs
        val repoRoot = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .firstOrNull { File(it, "cli/lib/crypto.mjs").exists() } ?: return
        val cryptoMjs = File(repoRoot, "cli/lib/crypto.mjs").toURI().toString()

        val phone = RelayCrypto.generateKeyPair()
        val phonePubB64 = RelayCrypto.toBase64Url(phone.publicKey)
        val deviceToken = "fp_live_interop_token"

        val script = """
            import { generateX25519KeyPair, deriveSymmetricKey, sealPayload } from "$cryptoMjs";
            const cli = generateX25519KeyPair();
            const key = deriveSymmetricKey(cli.privateKey, "$phonePubB64", "$phonePubB64", cli.publicKeyB64);
            const box = sealPayload(key, JSON.stringify({ id: "ev-node-1", type: "commit", atEpochMs: 1730000000123 }), "$deviceToken");
            console.log(JSON.stringify({ cliPub: cli.publicKeyB64, nonce: box.nonce, ciphertext: box.ciphertext }));
        """.trimIndent()

        val proc = ProcessBuilder("node", "--input-type=module", "-e", script).start()
        val out = proc.inputStream.bufferedReader().readText().trim()
        val err = proc.errorStream.bufferedReader().readText().trim()
        check(proc.waitFor() == 0) { "Node interop script failed: $err" }

        val cliPub = Regex(""""cliPub":"([^"]+)"""").find(out)!!.groupValues[1]
        val nonce = Regex(""""nonce":"([^"]+)"""").find(out)!!.groupValues[1]
        val ciphertext = Regex(""""ciphertext":"([^"]+)"""").find(out)!!.groupValues[1]

        val cliPubBytes = RelayCrypto.fromBase64Url(cliPub)
        val phoneSymKey = RelayCrypto.deriveSymmetricKey(
            myPrivateKey = phone.privateKey,
            peerPublicKey = cliPubBytes,
            phonePublicKey = phone.publicKey,
            cliPublicKey = cliPubBytes,
        )
        val plain = RelayCrypto.open(phoneSymKey, nonce, ciphertext, deviceToken.encodeToByteArray())
        plain?.decodeToString() shouldBe """{"id":"ev-node-1","type":"commit","atEpochMs":1730000000123}"""
    }
}
