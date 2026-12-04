package app.flowpulse.server

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation as ClientContentNegotiation
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.contentLength
import io.ktor.server.request.header
import io.ktor.server.request.receive
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

public fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    val host = System.getenv("HOST") ?: "0.0.0.0"
    embeddedServer(CIO, port = port, host = host) {
        relayModule()
    }.start(wait = true)
}

@Serializable
public data class PairingCreateIn(
    val phonePublicKey: String,
    val deviceAuthHash: String,
    val pushPlatform: String? = null,
    val pushToken: String? = null,
)

@Serializable
public data class PairingCreateOut(
    val code: String,
    val deviceToken: String,
    val expiresAtEpochMs: Long,
)

@Serializable
public data class PairingCompleteIn(
    val cliPublicKey: String,
    val cliAuthHash: String? = null,
)

@Serializable
public data class PairingCompleteOut(
    val deviceToken: String,
    val phonePublicKey: String,
)

@Serializable
public data class PairingStatusOut(
    val status: String,
    val cliPublicKey: String? = null,
    val expiresAtEpochMs: Long,
)

@Serializable
public data class RelayEventIn(
    val deviceToken: String,
    val id: String,
    val sentAtEpochMs: Long,
    val nonce: String,
    val ciphertext: String,
)

@Serializable
public data class RelayEventAck(
    val accepted: Boolean,
    val reason: String? = null,
)

@Serializable
public data class QueuedEnvelope(
    val seq: Long,
    val id: String,
    val sentAtEpochMs: Long,
    val nonce: String,
    val ciphertext: String,
)

@Serializable
public data class QueuedEventsOut(
    val events: List<QueuedEnvelope>,
)

@Serializable
public data class PushTokenUpdateIn(
    val pushPlatform: String,
    val pushToken: String,
)

public data class RegisteredDevice(
    val deviceToken: String,
    val deviceAuthHash: String,
    val cliAuthHash: String?,
    val pushPlatform: String?,
    val pushToken: String?,
)

public fun interface PushForwarder {
    public suspend fun forward(device: RegisteredDevice, envelope: QueuedEnvelope)
}

/** Sends APNs / FCM push notifications when credentials are provided via environment variables. */
public class EnvPushForwarder(
    private val apnsToken: String? = System.getenv("APNS_AUTH_TOKEN"),
    private val apnsBundleId: String? = System.getenv("APNS_BUNDLE_ID") ?: "app.flowpulse",
    private val apnsHost: String = System.getenv("APNS_HOST") ?: "https://api.push.apple.com",
    private val fcmProjectId: String? = System.getenv("FCM_PROJECT_ID"),
    private val fcmBearerToken: String? = System.getenv("FCM_BEARER_TOKEN"),
) : PushForwarder {
    private val http by lazy {
        HttpClient(OkHttp) { install(ClientContentNegotiation) { json() } }
    }

    override suspend fun forward(device: RegisteredDevice, envelope: QueuedEnvelope) {
        val pushToken = device.pushToken?.takeIf { it.isNotBlank() } ?: return
        runCatching {
            when (device.pushPlatform) {
                "ios" -> if (!apnsToken.isNullOrBlank()) {
                    http.post("$apnsHost/3/device/$pushToken") {
                        header(HttpHeaders.Authorization, "bearer $apnsToken")
                        header("apns-topic", apnsBundleId)
                        header("apns-push-type", "background")
                        header("apns-priority", "10")
                        contentType(ContentType.Application.Json)
                        setBody(
                            buildJsonObject {
                                putJsonObject("aps") { put("content-available", 1) }
                                putJsonObject("flowpulse") {
                                    put("id", envelope.id)
                                    put("nonce", envelope.nonce)
                                    put("ciphertext", envelope.ciphertext)
                                }
                            },
                        )
                    }
                }
                "android" -> if (!fcmProjectId.isNullOrBlank() && !fcmBearerToken.isNullOrBlank()) {
                    http.post("https://fcm.googleapis.com/v1/projects/$fcmProjectId/messages:send") {
                        header(HttpHeaders.Authorization, "Bearer $fcmBearerToken")
                        contentType(ContentType.Application.Json)
                        setBody(
                            buildJsonObject {
                                putJsonObject("message") {
                                    put("token", pushToken)
                                    putJsonObject("android") { put("priority", "HIGH") }
                                    putJsonObject("data") {
                                        put("id", envelope.id)
                                        put("nonce", envelope.nonce)
                                        put("ciphertext", envelope.ciphertext)
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Stateless in-memory relay registry (plan §8, §9):
 * - Stores no accounts, emails, or plaintext events — only opaque device tokens & push tokens.
 * - Rate-limits per device (20/min), drops events older than 2 minutes, and deduplicates event IDs.
 */
public class RelayRegistry(
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val rateLimitPerMinute: Int = 20,
) {
    private val rng = SecureRandom()
    private val lock = Any()

    private class PairingSession(
        val code: String,
        val deviceToken: String,
        val phonePublicKey: String,
        val deviceAuthHash: String,
        val pushPlatform: String?,
        val pushToken: String?,
        val expiresAtMs: Long,
        var cliPublicKey: String? = null,
        var completed: Boolean = false,
    )

    private class DeviceBucket(
        var device: RegisteredDevice,
        var lastActivityMs: Long,
        var nextSeq: Long = 1L,
        val envelopes: ArrayDeque<QueuedEnvelope> = ArrayDeque(),
        val seenIds: LinkedHashMap<String, Long> = LinkedHashMap(),
        val recentTimestampsMs: ArrayDeque<Long> = ArrayDeque(),
    )

    private val pairings = HashMap<String, PairingSession>()
    private val devices = LinkedHashMap<String, DeviceBucket>()

    public sealed interface PostResult {
        public data class Accepted(val device: RegisteredDevice, val envelope: QueuedEnvelope) : PostResult
        public data object UnknownDevice : PostResult
        public data object Unauthorized : PostResult
        public data object RateLimited : PostResult
        public data object Stale : PostResult
        public data object Duplicate : PostResult
    }

    public sealed interface DeleteResult {
        public data object Deleted : DeleteResult
        public data object NotFound : DeleteResult
        public data object Unauthorized : DeleteResult
    }

    public sealed interface PushTokenResult {
        public data object Updated : PushTokenResult
        public data object NotFound : PushTokenResult
        public data object Unauthorized : PushTokenResult
    }

    public fun createPairing(req: PairingCreateIn): PairingCreateOut? = synchronized(lock) {
        val now = clockMs()
        pruneLocked(now)
        if (pairings.size >= MAX_PAIRINGS) return null
        var code = generatePairingCode()
        while (pairings.containsKey(code)) code = generatePairingCode()
        val tokenBytes = ByteArray(24).also(rng::nextBytes)
        val deviceToken = "fp_" + Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes)
        val expiresAt = now + PAIRING_TTL_MS
        pairings[code] = PairingSession(
            code = code,
            deviceToken = deviceToken,
            phonePublicKey = req.phonePublicKey,
            deviceAuthHash = req.deviceAuthHash,
            pushPlatform = req.pushPlatform,
            pushToken = req.pushToken,
            expiresAtMs = expiresAt,
        )
        PairingCreateOut(code = code, deviceToken = deviceToken, expiresAtEpochMs = expiresAt)
    }

    public fun completePairing(rawCode: String, req: PairingCompleteIn): PairingCompleteOut? = synchronized(lock) {
        val now = clockMs()
        pruneLocked(now)
        val normalized = normalizeCode(rawCode)
        val session = pairings[normalized] ?: return null
        if (session.completed || session.expiresAtMs <= now) return null

        // Enforce bounded device memory by evicting the oldest idle device when at capacity.
        while (devices.size >= MAX_DEVICES) {
            val oldestKey = devices.entries.minByOrNull { it.value.lastActivityMs }?.key ?: break
            devices.remove(oldestKey)
        }

        session.completed = true
        session.cliPublicKey = req.cliPublicKey
        val registered = RegisteredDevice(
            deviceToken = session.deviceToken,
            deviceAuthHash = session.deviceAuthHash,
            cliAuthHash = req.cliAuthHash,
            pushPlatform = session.pushPlatform,
            pushToken = session.pushToken,
        )
        devices[session.deviceToken] = DeviceBucket(registered, lastActivityMs = now)
        PairingCompleteOut(deviceToken = session.deviceToken, phonePublicKey = session.phonePublicKey)
    }

    public fun pollPairing(rawCode: String, bearerSecret: String?): PairingStatusOut? = synchronized(lock) {
        val now = clockMs()
        pruneLocked(now)
        val session = pairings[normalizeCode(rawCode)] ?: return null
        if (!matchesHash(bearerSecret, session.deviceAuthHash)) return null
        val out = PairingStatusOut(
            status = if (session.completed) "paired" else "pending",
            cliPublicKey = session.cliPublicKey,
            expiresAtEpochMs = session.expiresAtMs,
        )
        if (session.completed) pairings.remove(session.code)
        out
    }

    public fun updatePushToken(deviceToken: String, req: PushTokenUpdateIn, bearerSecret: String?): PushTokenResult =
        synchronized(lock) {
            val now = clockMs()
            pruneLocked(now)
            val bucket = devices[deviceToken] ?: return PushTokenResult.NotFound
            if (!matchesHash(bearerSecret, bucket.device.deviceAuthHash)) return PushTokenResult.Unauthorized
            bucket.device = bucket.device.copy(pushPlatform = req.pushPlatform, pushToken = req.pushToken)
            bucket.lastActivityMs = now
            PushTokenResult.Updated
        }

    public fun acceptEvent(req: RelayEventIn, bearerSecret: String?): PostResult = synchronized(lock) {
        val now = clockMs()
        pruneLocked(now)
        val bucket = devices[req.deviceToken] ?: return PostResult.UnknownDevice

        // Enforce Bearer <cliSecret> on POST /v1/events (Phase 10 security, P1 #6).
        val expectedCliHash = bucket.device.cliAuthHash
        if (expectedCliHash != null && !matchesHash(bearerSecret, expectedCliHash)) {
            return PostResult.Unauthorized
        }
        bucket.lastActivityMs = now

        // Per-device sliding 60s rate limit
        while (bucket.recentTimestampsMs.isNotEmpty() && now - bucket.recentTimestampsMs.first() >= 60_000L) {
            bucket.recentTimestampsMs.removeFirst()
        }
        if (bucket.recentTimestampsMs.size >= rateLimitPerMinute) {
            return PostResult.RateLimited
        }
        bucket.recentTimestampsMs.addLast(now)

        // Drop events older than 2 minutes (or > 2 min clock skew into future)
        if (kotlin.math.abs(now - req.sentAtEpochMs) > EVENT_TTL_MS) {
            return PostResult.Stale
        }

        // Idempotent deduplication by event ID
        if (bucket.seenIds.containsKey(req.id)) {
            return PostResult.Duplicate
        }
        bucket.seenIds[req.id] = now
        if (bucket.seenIds.size > MAX_SEEN_IDS) {
            val firstKey = bucket.seenIds.keys.first()
            bucket.seenIds.remove(firstKey)
        }

        val env = QueuedEnvelope(
            seq = bucket.nextSeq++,
            id = req.id,
            sentAtEpochMs = req.sentAtEpochMs,
            nonce = req.nonce,
            ciphertext = req.ciphertext,
        )
        bucket.envelopes.addLast(env)
        while (bucket.envelopes.size > MAX_QUEUED_PER_DEVICE) bucket.envelopes.removeFirst()
        PostResult.Accepted(bucket.device, env)
    }

    public fun pollEvents(deviceToken: String, afterSeq: Long, bearerSecret: String?): List<QueuedEnvelope>? =
        synchronized(lock) {
            val now = clockMs()
            pruneLocked(now)
            val bucket = devices[deviceToken] ?: return null
            if (!matchesHash(bearerSecret, bucket.device.deviceAuthHash)) return emptyList()
            bucket.lastActivityMs = now
            bucket.envelopes.filter { it.seq > afterSeq && now - it.sentAtEpochMs <= EVENT_TTL_MS }
        }

    public fun isAuthorizedDevice(deviceToken: String, bearerSecret: String?): Boolean = synchronized(lock) {
        val bucket = devices[deviceToken] ?: return false
        matchesHash(bearerSecret, bucket.device.deviceAuthHash)
    }

    public fun deleteDevice(deviceToken: String, bearerSecret: String?): DeleteResult = synchronized(lock) {
        val bucket = devices[deviceToken] ?: return DeleteResult.NotFound
        val device = bucket.device
        val cliHash = device.cliAuthHash
        val ok = matchesHash(bearerSecret, device.deviceAuthHash) ||
            (cliHash != null && matchesHash(bearerSecret, cliHash))
        if (!ok) return DeleteResult.Unauthorized
        devices.remove(deviceToken)
        DeleteResult.Deleted
    }

    private fun pruneLocked(now: Long) {
        pairings.entries.removeIf { (_, s) -> s.expiresAtMs <= now }
        devices.entries.removeIf { (_, b) -> now - b.lastActivityMs > DEVICE_IDLE_TTL_MS }
        devices.values.forEach { b ->
            while (b.envelopes.isNotEmpty() && now - b.envelopes.first().sentAtEpochMs > EVENT_TTL_MS) {
                b.envelopes.removeFirst()
            }
            b.seenIds.entries.removeIf { (_, seenAt) -> now - seenAt > SEEN_ID_TTL_MS }
        }
    }

    private fun generatePairingCode(): String {
        val chars = CharArray(9)
        for (i in chars.indices) {
            chars[i] = if (i == 4) '-' else ALPHABET[rng.nextInt(ALPHABET.length)]
        }
        return chars.concatToString()
    }

    private fun normalizeCode(raw: String): String {
        val clean = raw.trim().uppercase().replace("-", "").replace(" ", "")
        return if (clean.length == 8) "${clean.substring(0, 4)}-${clean.substring(4, 8)}" else raw.trim().uppercase()
    }

    private fun matchesHash(secret: String?, expectedB64Url: String): Boolean {
        if (secret.isNullOrBlank()) return false
        val actual = MessageDigest.getInstance("SHA-256").digest(secret.toByteArray(Charsets.UTF_8))
        val expected = runCatching { Base64.getUrlDecoder().decode(expectedB64Url) }.getOrNull() ?: return false
        return MessageDigest.isEqual(actual, expected)
    }

    public companion object {
        private const val ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
        public const val PAIRING_TTL_MS: Long = 10 * 60_000L
        public const val EVENT_TTL_MS: Long = 2 * 60_000L
        private const val SEEN_ID_TTL_MS: Long = 5 * 60_000L
        private const val DEVICE_IDLE_TTL_MS: Long = 30L * 24 * 60 * 60_000L
        private const val MAX_QUEUED_PER_DEVICE = 32
        private const val MAX_SEEN_IDS = 256
        public const val MAX_PAIRINGS: Int = 4_096
        public const val MAX_DEVICES: Int = 10_000
        public const val MAX_BODY_BYTES: Int = 16 * 1024
    }
}

public fun Application.relayModule(
    registry: RelayRegistry = RelayRegistry(),
    push: PushForwarder = EnvPushForwarder(),
) {
    val jsonCodec = Json { ignoreUnknownKeys = true; explicitNulls = false }
    install(ContentNegotiation) {
        json(jsonCodec)
    }
    install(StatusPages) {
        exception<PayloadTooLargeException> { call, _ ->
            call.respond(HttpStatusCode.PayloadTooLarge, mapOf("error" to "payload_too_large"))
        }
        exception<Throwable> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid_request"))
        }
    }

    routing {
        get("/healthz") {
            call.respond(HttpStatusCode.OK, mapOf("status" to "ok"))
        }

        post("/v1/pairings") {
            val req = call.receiveBounded<PairingCreateIn>(jsonCodec)
            if (req.phonePublicKey.isBlank() || req.deviceAuthHash.isBlank()) {
                call.respond(HttpStatusCode.BadRequest, mapOf("error" to "missing_fields"))
                return@post
            }
            val created = registry.createPairing(req)
            if (created == null) {
                call.respond(HttpStatusCode.ServiceUnavailable, mapOf("error" to "capacity_reached"))
            } else {
                call.respond(HttpStatusCode.Created, created)
            }
        }

        post("/v1/pairings/{code}/complete") {
            val code = call.parameters["code"].orEmpty()
            val req = call.receiveBounded<PairingCompleteIn>(jsonCodec)
            if (req.cliPublicKey.isBlank()) {
                call.respond(HttpStatusCode.BadRequest, mapOf("error" to "missing_cli_key"))
                return@post
            }
            val completed = registry.completePairing(code, req)
            if (completed == null) {
                call.respond(HttpStatusCode.NotFound, mapOf("error" to "invalid_or_expired_code"))
            } else {
                call.respond(HttpStatusCode.OK, completed)
            }
        }

        get("/v1/pairings/{code}") {
            val code = call.parameters["code"].orEmpty()
            val bearer = call.bearerToken()
            val status = registry.pollPairing(code, bearer)
            if (status == null) {
                call.respond(HttpStatusCode.NotFound, mapOf("error" to "invalid_or_expired_code"))
            } else {
                call.respond(HttpStatusCode.OK, status)
            }
        }

        post("/v1/events") {
            val req = call.receiveBounded<RelayEventIn>(jsonCodec)
            if (req.deviceToken.isBlank() || req.id.isBlank() || req.nonce.isBlank() || req.ciphertext.isBlank()) {
                call.respond(HttpStatusCode.BadRequest, RelayEventAck(false, "missing_fields"))
                return@post
            }
            when (val res = registry.acceptEvent(req, call.bearerToken())) {
                is RelayRegistry.PostResult.Accepted -> {
                    push.forward(res.device, res.envelope)
                    call.respond(HttpStatusCode.Accepted, RelayEventAck(true))
                }
                RelayRegistry.PostResult.UnknownDevice ->
                    call.respond(HttpStatusCode.NotFound, RelayEventAck(false, "unknown_device"))
                RelayRegistry.PostResult.Unauthorized ->
                    call.respond(HttpStatusCode.Unauthorized, RelayEventAck(false, "unauthorized"))
                RelayRegistry.PostResult.RateLimited ->
                    call.respond(HttpStatusCode.TooManyRequests, RelayEventAck(false, "rate_limited"))
                RelayRegistry.PostResult.Stale ->
                    call.respond(HttpStatusCode.Accepted, RelayEventAck(false, "stale"))
                RelayRegistry.PostResult.Duplicate ->
                    call.respond(HttpStatusCode.OK, RelayEventAck(false, "duplicate"))
            }
        }

        get("/v1/events") {
            val token = call.request.queryParameters["deviceToken"].orEmpty()
            val after = call.request.queryParameters["after"]?.toLongOrNull() ?: 0L
            val bearer = call.bearerToken()
            val events = registry.pollEvents(token, after, bearer)
            if (events == null) {
                call.respond(HttpStatusCode.NotFound, mapOf("error" to "unknown_device"))
            } else if (!registry.isAuthorizedDevice(token, bearer)) {
                call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "unauthorized"))
            } else {
                call.respond(HttpStatusCode.OK, QueuedEventsOut(events))
            }
        }

        put("/v1/devices/{deviceToken}/push-token") {
            val token = call.parameters["deviceToken"].orEmpty()
            val req = call.receiveBounded<PushTokenUpdateIn>(jsonCodec)
            if (req.pushPlatform.isBlank() || req.pushToken.isBlank()) {
                call.respond(HttpStatusCode.BadRequest, mapOf("error" to "missing_fields"))
                return@put
            }
            when (registry.updatePushToken(token, req, call.bearerToken())) {
                RelayRegistry.PushTokenResult.Updated -> call.respond(HttpStatusCode.NoContent)
                RelayRegistry.PushTokenResult.NotFound -> call.respond(HttpStatusCode.NotFound)
                RelayRegistry.PushTokenResult.Unauthorized -> call.respond(HttpStatusCode.Unauthorized)
            }
        }

        delete("/v1/devices/{deviceToken}") {
            val token = call.parameters["deviceToken"].orEmpty()
            when (registry.deleteDevice(token, call.bearerToken())) {
                RelayRegistry.DeleteResult.Deleted -> call.respond(HttpStatusCode.NoContent)
                RelayRegistry.DeleteResult.NotFound -> call.respond(HttpStatusCode.NotFound)
                RelayRegistry.DeleteResult.Unauthorized -> call.respond(HttpStatusCode.Unauthorized)
            }
        }
    }
}

private class PayloadTooLargeException : RuntimeException()

private suspend inline fun <reified T> io.ktor.server.application.ApplicationCall.receiveBounded(json: Json): T {
    val len = request.contentLength()
    if (len != null && len > RelayRegistry.MAX_BODY_BYTES) throw PayloadTooLargeException()
    val text = receiveText()
    if (text.toByteArray(Charsets.UTF_8).size > RelayRegistry.MAX_BODY_BYTES) throw PayloadTooLargeException()
    return json.decodeFromString(text)
}

private fun io.ktor.server.application.ApplicationCall.bearerToken(): String? =
    request.header(HttpHeaders.Authorization)
        ?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }
        ?.substringAfter(' ')
        ?.trim()
