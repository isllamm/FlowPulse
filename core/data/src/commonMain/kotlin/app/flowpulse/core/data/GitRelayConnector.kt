package app.flowpulse.core.data

import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.ConnectorError
import app.flowpulse.core.domain.model.ConnectorStatus
import app.flowpulse.core.domain.model.SignalTier
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.domain.port.ConnectorGateway
import app.flowpulse.core.domain.port.FlowSignalSource
import app.flowpulse.core.domain.port.TimeSource
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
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
import io.ktor.http.encodeURLParameter
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@Serializable
internal data class CreatePairingRequest(
    val phonePublicKey: String,
    val deviceAuthHash: String,
    val pushPlatform: String? = null,
    val pushToken: String? = null,
)

@Serializable
internal data class CreatePairingResponse(
    val code: String,
    val deviceToken: String,
    val expiresAtEpochMs: Long,
)

@Serializable
internal data class PollPairingResponse(
    val status: String,
    val cliPublicKey: String? = null,
    val expiresAtEpochMs: Long,
)

@Serializable
internal data class RelayEnvelopeDto(
    val seq: Long = 0,
    val id: String,
    val sentAtEpochMs: Long,
    val nonce: String,
    val ciphertext: String,
)

@Serializable
internal data class PollEventsResponse(
    val events: List<RelayEnvelopeDto>,
)

@Serializable
internal data class UpdatePushTokenRequest(
    val pushPlatform: String,
    val pushToken: String,
)

@Serializable
internal data class DecryptedRelayEvent(
    val id: String,
    val type: String,
    val atEpochMs: Long,
)

/**
 * Tier 2 connector (plan §8): pairs with `flowpulse-cli` via X25519 key agreement and
 * decrypts incoming E2E ChaCha20-Poly1305 events into [WorkstationSignal]s.
 */
internal class GitRelayConnector(
    engine: HttpClientEngine,
    private val vault: SecretVault,
    private val time: TimeSource,
    io: CoroutineDispatcher,
    private val pairPollInterval: Duration = 2.seconds,
    private val eventPollInterval: Duration = 3.seconds,
) : ConnectorGateway, FlowSignalSource {

    override val tier: SignalTier = SignalTier.GitRelay

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val client = HttpClient(engine) {
        install(ContentNegotiation) { json(json) }
    }
    private val scope = CoroutineScope(SupervisorJob() + io)
    private val dedupMutex = Mutex()
    private val seenEventIds = LinkedHashSet<String>()

    private val _signals = MutableSharedFlow<WorkstationSignal>(extraBufferCapacity = 32)
    private val _status = MutableStateFlow(loadSavedStatus())

    private var pairingJob: Job? = null
    private var pollEventsJob: Job? = null
    private var lastSeq: Long = 0L

    init {
        if (_status.value is ConnectorStatus.Paired) startEventPolling()
    }

    override fun signals(): Flow<WorkstationSignal> = _signals
    override fun observeStatus(): Flow<ConnectorStatus> = _status.asStateFlow()

    override suspend fun startPairing(relayUrl: String): Result<Unit> {
        val baseUrl = normalizeUrl(relayUrl)
        pairingJob?.cancel()
        pollEventsJob?.cancel()

        return runCatching {
            val kp = RelayCrypto.generateKeyPair()
            val deviceSecret = RelayCrypto.toBase64Url(secureRandomBytes(32))
            val authHash = RelayCrypto.toBase64Url(RelayCrypto.sha256(deviceSecret.encodeToByteArray()))
            val phonePubB64 = RelayCrypto.toBase64Url(kp.publicKey)

            val pushPlatform = vault.get(KEY_PUSH_PLATFORM)?.takeIf { it.isNotBlank() }
            val pushToken = vault.get(KEY_PUSH_TOKEN)?.takeIf { it.isNotBlank() }
            val resp = client.post("$baseUrl/v1/pairings") {
                contentType(ContentType.Application.Json)
                setBody(
                    CreatePairingRequest(
                        phonePublicKey = phonePubB64,
                        deviceAuthHash = authHash,
                        pushPlatform = pushPlatform,
                        pushToken = pushToken,
                    ),
                )
            }
            if (resp.status != HttpStatusCode.Created && resp.status != HttpStatusCode.OK) {
                _status.value = ConnectorStatus.Error(ConnectorError.RelayRejected, baseUrl)
                error("Relay rejected pairing: ${resp.status}")
            }
            val created: CreatePairingResponse = resp.body()
            val expiresAt = Instant.fromEpochMilliseconds(created.expiresAtEpochMs)
            val qrPayload =
                "flowpulse://pair?relay=${baseUrl.encodeURLParameter()}&code=${created.code}&pub=$phonePubB64"

            _status.value = ConnectorStatus.WaitingForLaptop(
                code = created.code,
                qrPayload = qrPayload,
                relayUrl = baseUrl,
                expiresAt = expiresAt,
            )

            pairingJob = scope.launch {
                awaitPairingCompletion(
                    baseUrl = baseUrl,
                    code = created.code,
                    deviceToken = created.deviceToken,
                    deviceSecret = deviceSecret,
                    phoneKeyPair = kp,
                    expiresAt = expiresAt,
                )
            }
        }.onFailure { err ->
            if (_status.value !is ConnectorStatus.Error) {
                _status.value = ConnectorStatus.Error(ConnectorError.NetworkUnavailable, baseUrl)
            }
            return Result.failure(err)
        }
    }

    private suspend fun awaitPairingCompletion(
        baseUrl: String,
        code: String,
        deviceToken: String,
        deviceSecret: String,
        phoneKeyPair: RelayCrypto.KeyPair,
        expiresAt: Instant,
    ) {
        while (time.clock.now() < expiresAt) {
            delay(pairPollInterval)
            val poll = runCatching {
                client.get("$baseUrl/v1/pairings/$code") {
                    header(HttpHeaders.Authorization, "Bearer $deviceSecret")
                }
            }.getOrNull() ?: continue

            if (poll.status == HttpStatusCode.NotFound || poll.status == HttpStatusCode.Gone) {
                _status.value = ConnectorStatus.Error(ConnectorError.PairingExpired, baseUrl)
                return
            }
            if (poll.status != HttpStatusCode.OK) continue
            val body = runCatching { poll.body<PollPairingResponse>() }.getOrNull() ?: continue
            val cliPubB64 = body.cliPublicKey
            if (body.status == "paired" && !cliPubB64.isNullOrBlank()) {
                val symKey = runCatching {
                    val cliPub = RelayCrypto.fromBase64Url(cliPubB64)
                    RelayCrypto.deriveSymmetricKey(
                        myPrivateKey = phoneKeyPair.privateKey,
                        peerPublicKey = cliPub,
                        phonePublicKey = phoneKeyPair.publicKey,
                        cliPublicKey = cliPub,
                    )
                }.getOrNull() ?: run {
                    _status.value = ConnectorStatus.Error(ConnectorError.RelayRejected, baseUrl)
                    return
                }

                val now = time.clock.now()
                vault.put(KEY_RELAY_URL, baseUrl)
                vault.put(KEY_DEVICE_TOKEN, deviceToken)
                vault.put(KEY_DEVICE_SECRET, deviceSecret)
                vault.put(KEY_SYM_KEY, RelayCrypto.toBase64Url(symKey))
                vault.put(KEY_PAIRED_AT, now.toEpochMilliseconds().toString())
                lastSeq = 0L

                _status.value = ConnectorStatus.Paired(
                    relayUrl = baseUrl,
                    tokenPreview = previewToken(deviceToken),
                    pairedAt = now,
                )
                startEventPolling()
                return
            }
        }
        _status.value = ConnectorStatus.Error(ConnectorError.PairingExpired, baseUrl)
    }

    override suspend fun unpair(): Result<Unit> = runCatching {
        pairingJob?.cancel()
        pollEventsJob?.cancel()
        val url = vault.get(KEY_RELAY_URL)
        val token = vault.get(KEY_DEVICE_TOKEN)
        val secret = vault.get(KEY_DEVICE_SECRET)
        clearLocalPairing()
        _status.value = ConnectorStatus.Disconnected
        if (url != null && token != null && secret != null) {
            runCatching {
                client.delete("$url/v1/devices/$token") {
                    header(HttpHeaders.Authorization, "Bearer $secret")
                }
            }
        }
    }

    override suspend fun updatePushToken(platform: String, token: String): Result<Unit> = runCatching {
        val cleanPlatform = platform.trim()
        val cleanToken = token.trim()
        if (cleanPlatform.isEmpty() || cleanToken.isEmpty()) return@runCatching
        vault.put(KEY_PUSH_PLATFORM, cleanPlatform)
        vault.put(KEY_PUSH_TOKEN, cleanToken)
        val url = vault.get(KEY_RELAY_URL) ?: return@runCatching
        val deviceToken = vault.get(KEY_DEVICE_TOKEN) ?: return@runCatching
        val secret = vault.get(KEY_DEVICE_SECRET) ?: return@runCatching
        client.put("$url/v1/devices/$deviceToken/push-token") {
            header(HttpHeaders.Authorization, "Bearer $secret")
            contentType(ContentType.Application.Json)
            setBody(UpdatePushTokenRequest(pushPlatform = cleanPlatform, pushToken = cleanToken))
        }
        Unit
    }

    override suspend fun ingestPushPayload(id: String, nonceB64: String, ciphertextB64: String): Result<Boolean> =
        runCatching {
            val token = vault.get(KEY_DEVICE_TOKEN) ?: return@runCatching false
            val keyB64 = vault.get(KEY_SYM_KEY) ?: return@runCatching false
            val key = RelayCrypto.fromBase64Url(keyB64)
            processEncryptedEnvelope(token, key, id, nonceB64, ciphertextB64)
        }

    private fun startEventPolling() {
        pollEventsJob?.cancel()
        pollEventsJob = scope.launch {
            var currentDelay = eventPollInterval
            while (true) {
                val url = vault.get(KEY_RELAY_URL) ?: break
                val token = vault.get(KEY_DEVICE_TOKEN) ?: break
                val secret = vault.get(KEY_DEVICE_SECRET) ?: break
                val keyB64 = vault.get(KEY_SYM_KEY) ?: break
                val key = runCatching { RelayCrypto.fromBase64Url(keyB64) }.getOrNull() ?: break

                val resp = runCatching {
                    client.get("$url/v1/events") {
                        header(HttpHeaders.Authorization, "Bearer $secret")
                        parameter("deviceToken", token)
                        parameter("after", lastSeq)
                    }
                }.getOrNull()

                when (resp?.status) {
                    HttpStatusCode.OK -> {
                        currentDelay = eventPollInterval
                        val body = runCatching { resp.body<PollEventsResponse>() }.getOrNull()
                        body?.events?.forEach { env ->
                            if (env.seq > lastSeq) lastSeq = env.seq
                            processEncryptedEnvelope(token, key, env.id, env.nonce, env.ciphertext)
                        }
                    }
                    HttpStatusCode.NotFound -> {
                        // Phase 10 security/resilience: never wipe local keys on a transient 404
                        // (e.g. stateless relay restart). Unpair from CLI sends an E2E-signed `unpair` event.
                        currentDelay = minOf(currentDelay * 2, MAX_BACKOFF_INTERVAL)
                    }
                    else -> {
                        currentDelay = minOf(currentDelay * 2, MAX_BACKOFF_INTERVAL)
                    }
                }
                delay(currentDelay)
            }
        }
    }

    private suspend fun processEncryptedEnvelope(
        deviceToken: String,
        key: ByteArray,
        envelopeId: String,
        nonceB64: String,
        ciphertextB64: String,
    ): Boolean {
        val plainBytes = RelayCrypto.open(
            key = key,
            nonceB64 = nonceB64,
            ciphertextB64 = ciphertextB64,
            aad = deviceToken.encodeToByteArray(),
        ) ?: return false

        val payload = runCatching { json.decodeFromString<DecryptedRelayEvent>(plainBytes.decodeToString()) }
            .getOrNull() ?: return false

        if (payload.id != envelopeId) return false

        // Defense-in-depth: drop replayed or stale (> 2 min) events even after decryption (plan §8, §10).
        val now = time.clock.now()
        val eventAt = Instant.fromEpochMilliseconds(payload.atEpochMs)
        if ((now - eventAt).absoluteValue > MAX_EVENT_AGE) return false

        val isNew = dedupMutex.withLock {
            if (!seenEventIds.add(payload.id)) false
            else {
                if (seenEventIds.size > MAX_SEEN_IDS) {
                    val oldest = seenEventIds.first()
                    seenEventIds.remove(oldest)
                }
                true
            }
        }
        if (!isNew) return false

        if (payload.type == "unpair") {
            pollEventsJob?.cancel()
            clearLocalPairing()
            _status.value = ConnectorStatus.Disconnected
            return true
        }

        val signal = when (payload.type) {
            "commit" -> WorkstationSignal.BoundaryOpened(Boundary.Commit, eventAt)
            "build" -> WorkstationSignal.BoundaryOpened(Boundary.BuildWait, eventAt)
            "idle" -> WorkstationSignal.BoundaryOpened(Boundary.IdlePause, eventAt)
            "meeting_start" -> WorkstationSignal.MeetingStarted(eventAt)
            "meeting_end" -> WorkstationSignal.MeetingEnded(eventAt)
            "focus" -> WorkstationSignal.FocusStarted(eventAt)
            else -> return false
        }

        _signals.emit(signal)
        val current = _status.value
        if (current is ConnectorStatus.Paired) {
            _status.value = current.copy(lastSignalAt = now)
        }
        return true
    }

    private fun loadSavedStatus(): ConnectorStatus {
        val url = vault.get(KEY_RELAY_URL) ?: return ConnectorStatus.Disconnected
        val token = vault.get(KEY_DEVICE_TOKEN) ?: return ConnectorStatus.Disconnected
        vault.get(KEY_SYM_KEY) ?: return ConnectorStatus.Disconnected
        val pairedAtMs = vault.get(KEY_PAIRED_AT)?.toLongOrNull() ?: time.clock.now().toEpochMilliseconds()
        return ConnectorStatus.Paired(
            relayUrl = url,
            tokenPreview = previewToken(token),
            pairedAt = Instant.fromEpochMilliseconds(pairedAtMs),
        )
    }

    private fun clearLocalPairing() {
        vault.remove(KEY_RELAY_URL)
        vault.remove(KEY_DEVICE_TOKEN)
        vault.remove(KEY_DEVICE_SECRET)
        vault.remove(KEY_SYM_KEY)
        vault.remove(KEY_PAIRED_AT)
    }

    private fun normalizeUrl(raw: String): String =
        raw.trim().trimEnd('/').ifEmpty { DEFAULT_RELAY_URL }

    private fun previewToken(token: String): String =
        if (token.length <= 6) token else "••••${token.takeLast(4)}"

    internal companion object {
        const val DEFAULT_RELAY_URL = "http://localhost:8080"
        private const val KEY_RELAY_URL = "relay.url"
        private const val KEY_DEVICE_TOKEN = "relay.device_token"
        private const val KEY_DEVICE_SECRET = "relay.device_secret"
        private const val KEY_SYM_KEY = "relay.sym_key"
        private const val KEY_PAIRED_AT = "relay.paired_at_ms"
        private const val KEY_PUSH_PLATFORM = "relay.push_platform"
        private const val KEY_PUSH_TOKEN = "relay.push_token"
        private const val MAX_SEEN_IDS = 128
        private val MAX_EVENT_AGE = 2.minutes
        private val MAX_BACKOFF_INTERVAL = 30.seconds
    }
}
