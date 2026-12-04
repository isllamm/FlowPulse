package app.flowpulse.android

import app.flowpulse.core.domain.usecase.IngestRelayPushUseCase
import app.flowpulse.core.domain.usecase.UpdateRelayPushTokenUseCase
import app.flowpulse.shared.AppScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform

/**
 * Entry point for FCM token updates and high-priority data-message relay pushes on Android
 * (plan §14 Phase 10). Kept decoupled from Firebase SDK init so builds stay reproducible
 * without a committed `google-services.json`.
 */
object FlowPulsePushBridge {
    fun onFcmTokenRefresh(token: String) {
        val koin = KoinPlatform.getKoinOrNull() ?: return
        val scope = koin.get<CoroutineScope>(AppScope)
        scope.launch {
            koin.get<UpdateRelayPushTokenUseCase>()(platform = "android", token = token)
        }
    }

    suspend fun onRelayPushPayload(id: String, nonce: String, ciphertext: String): Boolean {
        val koin = KoinPlatform.getKoinOrNull() ?: return false
        return koin.get<IngestRelayPushUseCase>()(id, nonce, ciphertext).getOrDefault(false)
    }
}
