package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import dev.ribod.storestudio.video.model.MediaItem
import dev.ribod.storestudio.video.model.MediaTrack
import dev.ribod.storestudio.video.model.Problem
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

/** What every shader receives, so the file only has the part that draws. */
private const val HEADER = """
uniform float2 size;
uniform float time;
uniform half4 color1;
uniform half4 color2;
uniform half4 color3;
"""

internal fun compileShader(code: String): Result<RuntimeEffect> =
    runCatching { RuntimeEffect.makeForShader(HEADER + code) }

internal fun DrawScope.shader(
    video: VideoPainter,
    item: MediaItem,
    code: String,
    target: Rect,
    seconds: Double,
    alpha: Float,
) {
    val effect = video.effect(code) ?: return
    val colors = item.colors.orEmpty().map(::color)
    val brush = object : ShaderBrush() {
        override fun createShader(size: Size): Shader = RuntimeShaderBuilder(effect).run {
            uniform("size", target.width, target.height)
            uniform("time", seconds.toFloat())
            repeat(COLORS) {
                val color = colors.getOrNull(it) ?: colors.lastOrNull()
                    ?: androidx.compose.ui.graphics.Color.White
                uniform("color${it + 1}", color.red, color.green, color.blue, color.alpha)
            }
            makeShader().asComposeShader()
        }
    }
    translate(target.left, target.top) { drawRect(brush, size = target.size, alpha = alpha) }
}

internal fun VideoPainter.shaderProblems(): List<Problem> =
    project.tracks.filterIsInstance<MediaTrack>().flatMap { it.items }.mapNotNull { item ->
        val code = item.shader ?: return@mapNotNull null
        val broken = compileShader(code).exceptionOrNull() ?: return@mapNotNull null
        Problem(true, item.id, "the shader does not compile: ${broken.message?.trim()}")
    }

private const val COLORS = 3
