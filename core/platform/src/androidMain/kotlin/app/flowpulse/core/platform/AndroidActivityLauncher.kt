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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/**
 * Tracks the foreground [ComponentActivity] so platform ports (Calendar, Health Connect, Notifications)
 * can launch OS permission contracts on demand without leaking Activity into `:core:domain`.
 *
 * Survives [ComponentActivity] recreation (e.g. screen rotation while a permission dialog is showing)
 * by re-registering active pending keys on the recreated activity's `activityResultRegistry`.
 */
public object AndroidActivityLauncher : Application.ActivityLifecycleCallbacks {
    private class PendingRequest<I, O>(
        val key: String,
        val contract: ActivityResultContract<I, O>,
        val onResult: (O) -> Unit,
        val onAbandoned: () -> Unit,
    ) {
        var launcher: ActivityResultLauncher<I>? = null
        var boundActivity: WeakReference<ComponentActivity>? = null

        fun registerOn(activity: ComponentActivity): ActivityResultLauncher<I> {
            launcher?.unregister()
            val registered = activity.activityResultRegistry.register(key, contract) { output ->
                launcher?.unregister()
                launcher = null
                onResult(output)
            }
            launcher = registered
            boundActivity = WeakReference(activity)
            return registered
        }

        fun unregisterIfBoundTo(activity: ComponentActivity) {
            if (boundActivity?.get() === activity) {
                launcher?.unregister()
                launcher = null
                boundActivity = null
            }
        }

        fun clear() {
            launcher?.unregister()
            launcher = null
            boundActivity = null
        }
    }

    @Volatile private var currentRef: WeakReference<ComponentActivity>? = null
    private val nextKey = AtomicInteger(0)
    private val pending = ConcurrentHashMap<String, PendingRequest<*, *>>()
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
                lateinit var req: PendingRequest<I, O>
                req = PendingRequest(
                    key = key,
                    contract = contract,
                    onResult = { output ->
                        pending.remove(key)
                        if (cont.isActive) cont.resume(output)
                    },
                    onAbandoned = {
                        pending.remove(key)
                        if (cont.isActive) cont.resume(null)
                    },
                )
                pending[key] = req
                val launcher = req.registerOn(activity)
                cont.invokeOnCancellation {
                    pending.remove(key)
                    req.clear()
                }
                runCatching { launcher.launch(input) }
                    .onFailure {
                        pending.remove(key)
                        req.clear()
                        if (cont.isActive) cont.resume(null)
                    }
            }
        }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (activity is ComponentActivity) {
            currentRef = WeakReference(activity)
            // Re-bind any in-flight permission request after configuration change so the OS result resumes it.
            pending.values.forEach { it.registerOn(activity) }
        }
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
        if (activity is ComponentActivity) {
            pending.values.toList().forEach { req ->
                req.unregisterIfBoundTo(activity)
                if (activity.isFinishing && !activity.isChangingConfigurations) {
                    req.onAbandoned()
                }
            }
        }
    }
}
