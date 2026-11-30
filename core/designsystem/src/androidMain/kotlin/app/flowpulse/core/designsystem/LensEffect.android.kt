package app.flowpulse.core.designsystem

import android.annotation.TargetApi
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect

/** Android 13+ only (AGSL runtime shaders). Checked once by compiling the shader. */
private val lensSupported: Boolean by lazy {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        runCatching { buildLens(LensSpec(64f, 64f, 8f, 16f, 8f, 8f, 0f, 1f)) }.isSuccess
}

internal actual fun lensRenderingSupported(): Boolean = lensSupported

internal actual fun createLensRenderEffect(spec: LensSpec): RenderEffect? {
    if (!lensSupported) return null
    return runCatching { buildLens(spec) }.getOrNull()
}

@TargetApi(Build.VERSION_CODES.TIRAMISU)
private fun buildLens(spec: LensSpec): RenderEffect {
    val shader = RuntimeShader(LENS_SHADER_SOURCE)
    shader.setFloatUniform("size", spec.width, spec.height)
    shader.setFloatUniform("margin", spec.margin)
    shader.setFloatUniform("radius", spec.radius)
    shader.setFloatUniform("band", spec.band)
    shader.setFloatUniform("amount", spec.amount)
    shader.setFloatUniform("saturation", spec.saturation)
    val lens = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
    val effect = if (spec.blur > 0.5f) {
        val blur = android.graphics.RenderEffect.createBlurEffect(spec.blur, spec.blur, Shader.TileMode.CLAMP)
        // Inner effect runs first: blur the backdrop, then bend it.
        android.graphics.RenderEffect.createChainEffect(lens, blur)
    } else {
        lens
    }
    return effect.asComposeRenderEffect()
}
