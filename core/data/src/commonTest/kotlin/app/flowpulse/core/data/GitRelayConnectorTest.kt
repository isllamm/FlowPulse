package app.flowpulse.core.data

import app.cash.turbine.test
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.ConnectorStatus
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.testing.FakeTimeSource
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

class GitRelayConnectorTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun `pairs via X25519, decrypts commit boundary, deduplicates replays, and drops stale events`() = runTest {
        val time = FakeTimeSource()
        val vault = object : SecretVault {
            private val map = mutableMapOf<String, String>()
            override fun put(key: String, value: String) { map[key] = value }
            override fun get(key: String): String? = map[key]
            override fun remove(key: String) { map.remove(key) }
        }

        val cliKp = RelayCrypto.generateKeyPair()
        val cliPubB64 = RelayCrypto.toBase64Url(cliKp.publicKey)
        var capturedPhonePub: ByteArray? = null
        val deviceToken = "fp_tok_abcdef1234"
        var unpairCalled = false

        val engine = MockEngine { request ->
            val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            when {
                request.url.encodedPath == "/v1/pairings" -> {
                    val bodyText = request.body.toByteArray().decodeToString()
                    val req = json.decodeFromString<CreatePairingRequest>(bodyText)
                    capturedPhonePub = RelayCrypto.fromBase64Url(req.phonePublicKey)
                    respond(
                        content = """{"code":"ABCD-2345","deviceToken":"$deviceToken","expiresAtEpochMs":${(time.now + 10.minutes).toEpochMilliseconds()}}""",
                        status = HttpStatusCode.Created,
                        headers = jsonHeaders,
                    )
                }
                request.url.encodedPath == "/v1/pairings/ABCD-2345" -> {
                    respond(
                        content = """{"status":"paired","cliPublicKey":"$cliPubB64","expiresAtEpochMs":${(time.now + 10.minutes).toEpochMilliseconds()}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders,
                    )
                }
                request.url.encodedPath == "/v1/events" -> {
                    respond(content = """{"events":[]}""", status = HttpStatusCode.OK, headers = jsonHeaders)
                }
                request.url.encodedPath == "/v1/devices/$deviceToken" -> {
                    unpairCalled = true
                    respond(content = "", status = HttpStatusCode.NoContent)
                }
                else -> respond(content = "", status = HttpStatusCode.NotFound)
            }
        }

        val connector = GitRelayConnector(
            engine = engine,
            vault = vault,
            time = time,
            io = Dispatchers.Default,
            pairPollInterval = 10.milliseconds,
            eventPollInterval = 500.milliseconds,
        )

        connector.observeStatus().test {
            awaitItem() shouldBe ConnectorStatus.Disconnected
            connector.startPairing("https://relay.example.com").isSuccess shouldBe true

            val waiting = awaitItem().shouldBeInstanceOf<ConnectorStatus.WaitingForLaptop>()
            waiting.code shouldBe "ABCD-2345"

            val paired = awaitItem().shouldBeInstanceOf<ConnectorStatus.Paired>()
            paired.tokenPreview shouldBe "••••1234"
            cancelAndIgnoreRemainingEvents()
        }

        // Derive the exact same E2E key on the simulated laptop CLI
        val phonePub = requireNotNull(capturedPhonePub)
        val cliSymKey = RelayCrypto.deriveSymmetricKey(
            myPrivateKey = cliKp.privateKey,
            peerPublicKey = phonePub,
            phonePublicKey = phonePub,
            cliPublicKey = cliKp.publicKey,
        )
        val aad = deviceToken.encodeToByteArray()

        connector.signals().test {
            val freshJson = """{"id":"ev-1","type":"commit","atEpochMs":${time.now.toEpochMilliseconds()}}"""
            val box = RelayCrypto.seal(cliSymKey, freshJson.encodeToByteArray(), aad)

            // 1. Fresh valid commit -> emits BoundaryOpened(Commit)
            connector.ingestPushPayload("ev-1", box.nonceB64, box.ciphertextB64).getOrThrow() shouldBe true
            awaitItem() shouldBe WorkstationSignal.BoundaryOpened(Boundary.Commit, time.now)

            // 2. Duplicate / replayed event -> rejected (Plan §10: produces only one boundary)
            connector.ingestPushPayload("ev-1", box.nonceB64, box.ciphertextB64).getOrThrow() shouldBe false
            expectNoEvents()

            // 3. Stale event (> 2 min old) -> dropped (Plan §8)
            val staleAt = (time.now - 3.minutes).toEpochMilliseconds()
            val staleBox = RelayCrypto.seal(cliSymKey, """{"id":"ev-2","type":"commit","atEpochMs":$staleAt}""".encodeToByteArray(), aad)
            connector.ingestPushPayload("ev-2", staleBox.nonceB64, staleBox.ciphertextB64).getOrThrow() shouldBe false
            expectNoEvents()

            cancelAndIgnoreRemainingEvents()
        }

        connector.unpair().isSuccess shouldBe true
        unpairCalled shouldBe true
    }

    @Test fun `transient 404 after relay restart does not wipe local pairing keys and push token updates work`() = runTest {
        val time = FakeTimeSource()
        val vault = object : SecretVault {
            val map = mutableMapOf(
                "relay.url" to "https://relay.example.com",
                "relay.device_token" to "fp_tok_existing",
                "relay.device_secret" to "dev-secret",
                "relay.sym_key" to RelayCrypto.toBase64Url(ByteArray(32) { 7 }),
                "relay.paired_at_ms" to time.now.toEpochMilliseconds().toString(),
            )
            override fun put(key: String, value: String) { map[key] = value }
            override fun get(key: String): String? = map[key]
            override fun remove(key: String) { map.remove(key) }
        }

        var updatedPushToken: UpdatePushTokenRequest? = null
        val engine = MockEngine { request ->
            when {
                request.url.encodedPath == "/v1/events" ->
                    respond(content = """{"error":"unknown_device"}""", status = HttpStatusCode.NotFound)
                request.url.encodedPath == "/v1/devices/fp_tok_existing/push-token" -> {
                    updatedPushToken = json.decodeFromString(request.body.toByteArray().decodeToString())
                    respond(content = "", status = HttpStatusCode.NoContent)
                }
                else -> respond(content = "", status = HttpStatusCode.NoContent)
            }
        }

        val connector = GitRelayConnector(
            engine = engine,
            vault = vault,
            time = time,
            io = Dispatchers.Default,
            pairPollInterval = 10.milliseconds,
            eventPollInterval = 20.milliseconds,
        )

        kotlinx.coroutines.delay(60.milliseconds)
        // Keys must survive transient 404!
        vault.get("relay.device_token") shouldBe "fp_tok_existing"
        connector.observeStatus().test {
            awaitItem().shouldBeInstanceOf<ConnectorStatus.Paired>()
            cancelAndIgnoreRemainingEvents()
        }

        connector.updatePushToken("ios", "apns_deadbeef").isSuccess shouldBe true
        updatedPushToken shouldBe UpdatePushTokenRequest("ios", "apns_deadbeef")
        connector.unpair()
    }
}
