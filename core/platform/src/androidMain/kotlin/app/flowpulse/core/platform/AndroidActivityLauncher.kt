package app.flowpulse.core.platform

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/**
 * Tracks the foreground [ComponentActivity] so platform ports (Calendar, Health Connect)
 * can launch OS permission contracts on demand without leaking Activity into `:core:domain`.
 */
public object AndroidActivityLauncher : Application.ActivityLifecycleCallbacks {
    @Volatile private var currentRef: WeakReference<ComponentActivity>? = null
    private val nextKey = AtomicInteger(0)
    @Volatile private var installed = false

    public fun install(application: Application) {
        if (installed) return
        installed = true
        application.registerActivityLifecycleCallbacks(this)
    }

    public suspend fun <I, O> launch(contract: ActivityResultContract<I, O>, input: I): O? =
        withContext(Dispatchers.Main.immediate) {
            val activity = currentRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
                ?: return@withContext null
            suspendCancellableCoroutine { cont ->
                val key = "flowpulse_req_${nextKey.incrementAndGet()}"
                var launcher: ActivityResultLauncher<I>? = null
                launcher = activity.activityResultRegistry.register(key, contract) { output ->
                    launcher?.unregister()
                    if (cont.isActive) cont.resume(output)
                }
                cont.invokeOnCancellation { launcher.unregister() }
                runCatching { launcher.launch(input) }
                    .onFailure {
                        launcher.unregister()
                        if (cont.isActive) cont.resume(null)
                    }
            }
        }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (activity is ComponentActivity) currentRef = WeakReference(activity)
    }

    override fun onActivityStarted(activity: Activity) {
        if (activity is ComponentActivity) currentRef = WeakReference(activity)
    }

    override fun onActivityResumed(activity: Activity) {
        if (activity is ComponentActivity) currentRef = WeakReference(activity)
    }

    override fun onActivityPaused(activity: Activity): Unit = Unit
    override fun onActivityStopped(activity: Activity): Unit = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle): Unit = Unit

    override fun onActivityDestroyed(activity: Activity) {
        if (currentRef?.get() === activity) currentRef = null
    }
}
