package app.flowpulse.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.Flow

/** Collects one-shot MVI effects only while the screen is at least STARTED (not lost, not replayed). */
@Composable
public fun <E> CollectEffects(effects: Flow<E>, onEffect: suspend (E) -> Unit) {
    val owner = LocalLifecycleOwner.current
    val handler = rememberUpdatedState(onEffect)
    LaunchedEffect(effects, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            effects.collect { handler.value(it) }
        }
    }
}
