package app.flowpulse.core.designsystem

import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

/** SkSL compiled once. `null` if this device rejects the shader. */
private val lensEffect: RuntimeEffect? by lazy {
    runCatching { RuntimeEffect.makeForShader(LENS_SHADER_SOURCE) }.getOrNull()
}

internal actual fun lensRenderingSupported(): Boolean = lensEffect != null

internal actual fun createLensRenderEffect(spec: LensSpec): RenderEffect? {
    val effect = lensEffect ?: return null
    return runCatching {
        val builder = RuntimeShaderBuilder(effect)
        builder.uniform("size", spec.width, spec.height)
        builder.uniform("margin", spec.margin)
        builder.uniform("radius", spec.radius)
        builder.uniform("band", spec.band)
        builder.uniform("amount", spec.amount)
        builder.uniform("saturation", spec.saturation)
        // The blur feeds the shader's `content` input: blur first, then bend.
        val blur = if (spec.blur > 0.5f) ImageFilter.makeBlur(spec.blur, spec.blur, FilterTileMode.CLAMP) else null
        ImageFilter.makeRuntimeShader(builder, "content", blur).asComposeRenderEffect()
    }.getOrNull()
}
