package app.flowpulse.server

import io.kotest.matchers.shouldBe
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import java.security.MessageDigest
import java.util.Base64

class RelayServerTest {
    private fun sha256B64Url(secret: String): String =
        Base64.getUrlEncoder().withoutPadding()
            .encodeToString(MessageDigest.getInstance("SHA-256").digest(secret.toByteArray()))

    @Test fun `pairing exchange is one-time, deduplicates replays, drops stale events, rate-limits and unpairs`() = testApplication {
        var nowMs = 1_730_000_000_000L
        val forwarded = mutableListOf<QueuedEnvelope>()
        val registry = RelayRegistry(clockMs = { nowMs }, rateLimitPerMinute = 3)

        application {
            relayModule(registry = registry, push = { _, env -> forwarded += env })
        }

        val client = createClient { install(ContentNegotiation) { json() } }
        val phoneSecret = "phone-secret-token"
        val cliSecret = "cli-secret-token"

        // 1. Phone starts pairing
        val created = client.post("/v1/pairings") {
            contentType(ContentType.Application.Json)
            setBody(PairingCreateIn("phone_pub_xyz", sha256B64Url(phoneSecret), "ios", "apns_tok_1"))
        }.apply { status shouldBe HttpStatusCode.Created }.body<PairingCreateOut>()

        // 2. Laptop CLI completes pairing once; a second attempt is rejected
        val completed = client.post("/v1/pairings/${created.code.lowercase().replace("-", "")}/complete") {
            contentType(ContentType.Application.Json)
            setBody(PairingCompleteIn("cli_pub_abc", sha256B64Url(cliSecret)))
        }.apply { status shouldBe HttpStatusCode.OK }.body<PairingCompleteOut>()
        completed.deviceToken shouldBe created.deviceToken
        completed.phonePublicKey shouldBe "phone_pub_xyz"

        client.post("/v1/pairings/${created.code}/complete") {
            contentType(ContentType.Application.Json)
            setBody(PairingCompleteIn("attacker_pub"))
        }.status shouldBe HttpStatusCode.NotFound

        // 3. Phone polls pairing status and gets cliPublicKey
        val pollStatus = client.get("/v1/pairings/${created.code}") {
            header(HttpHeaders.Authorization, "Bearer $phoneSecret")
        }.apply { status shouldBe HttpStatusCode.OK }.body<PairingStatusOut>()
        pollStatus.status shouldBe "paired"
        pollStatus.cliPublicKey shouldBe "cli_pub_abc"

        // 4. Unauthorized event post is rejected (401); valid Bearer cliSecret is accepted and forwarded once
        client.post("/v1/events") {
            contentType(ContentType.Application.Json)
            setBody(RelayEventIn(created.deviceToken, "ev-unauth", nowMs, "nonce0", "cipher0"))
        }.status shouldBe HttpStatusCode.Unauthorized
        forwarded.size shouldBe 0

        client.post("/v1/events") {
            header(HttpHeaders.Authorization, "Bearer $cliSecret")
            contentType(ContentType.Application.Json)
            setBody(RelayEventIn(created.deviceToken, "ev-1", nowMs, "nonce1", "cipher1"))
        }.apply {
            status shouldBe HttpStatusCode.Accepted
            body<RelayEventAck>().accepted shouldBe true
        }
        forwarded.size shouldBe 1

        // 4b. Oversized body (> 16 KB) is rejected with 413 Payload Too Large
        client.post("/v1/events") {
            header(HttpHeaders.Authorization, "Bearer $cliSecret")
            contentType(ContentType.Application.Json)
            setBody(RelayEventIn(created.deviceToken, "ev-huge", nowMs, "nonce1", "x".repeat(20_000)))
        }.status shouldBe HttpStatusCode.PayloadTooLarge

        // 4c. Push token refresh works with deviceSecret and rejects wrong secret
        client.put("/v1/devices/${created.deviceToken}/push-token") {
            header(HttpHeaders.Authorization, "Bearer wrong-secret")
            contentType(ContentType.Application.Json)
            setBody(PushTokenUpdateIn("ios", "apns_tok_2"))
        }.status shouldBe HttpStatusCode.Unauthorized

        client.put("/v1/devices/${created.deviceToken}/push-token") {
            header(HttpHeaders.Authorization, "Bearer $phoneSecret")
            contentType(ContentType.Application.Json)
            setBody(PushTokenUpdateIn("ios", "apns_tok_2"))
        }.status shouldBe HttpStatusCode.NoContent

        // 5. Duplicate / replayed event -> produces NO second forward (Plan §10)
        client.post("/v1/events") {
            header(HttpHeaders.Authorization, "Bearer $cliSecret")
            contentType(ContentType.Application.Json)
            setBody(RelayEventIn(created.deviceToken, "ev-1", nowMs, "nonce1", "cipher1"))
        }.apply {
            status shouldBe HttpStatusCode.OK
            body<RelayEventAck>() shouldBe RelayEventAck(false, "duplicate")
        }
        forwarded.size shouldBe 1

        // 6. Stale event (> 2 min old) -> dropped (Plan §8)
        client.post("/v1/events") {
            header(HttpHeaders.Authorization, "Bearer $cliSecret")
            contentType(ContentType.Application.Json)
            setBody(RelayEventIn(created.deviceToken, "ev-stale", nowMs - 180_000L, "nonce2", "cipher2"))
        }.apply {
            status shouldBe HttpStatusCode.Accepted
            body<RelayEventAck>() shouldBe RelayEventAck(false, "stale")
        }
        forwarded.size shouldBe 1

        // 7. Rate limit (> 3 requests in 60s) -> 429 Too Many Requests
        client.post("/v1/events") {
            header(HttpHeaders.Authorization, "Bearer $cliSecret")
            contentType(ContentType.Application.Json)
            setBody(RelayEventIn(created.deviceToken, "ev-rate", nowMs, "nonce3", "cipher3"))
        }.status shouldBe HttpStatusCode.TooManyRequests

        // 8. Phone pulls queued event
        val queued = client.get("/v1/events") {
            header(HttpHeaders.Authorization, "Bearer $phoneSecret")
            parameter("deviceToken", created.deviceToken)
            parameter("after", 0)
        }.apply { status shouldBe HttpStatusCode.OK }.body<QueuedEventsOut>()
        queued.events.map { it.id } shouldBe listOf("ev-1")

        // 9. CLI unpairs with its own secret -> deletes device token; unauthorized attempt fails first
        client.delete("/v1/devices/${created.deviceToken}") {
            header(HttpHeaders.Authorization, "Bearer wrong-secret")
        }.status shouldBe HttpStatusCode.Unauthorized

        client.delete("/v1/devices/${created.deviceToken}") {
            header(HttpHeaders.Authorization, "Bearer $cliSecret")
        }.status shouldBe HttpStatusCode.NoContent

        client.get("/v1/events") {
            header(HttpHeaders.Authorization, "Bearer $phoneSecret")
            parameter("deviceToken", created.deviceToken)
        }.status shouldBe HttpStatusCode.NotFound
    }
}
