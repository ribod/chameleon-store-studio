package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

private const val WAVE_LAYERS = 4
private const val WAVE_STEPS = 28

/** Layers of soft hills that slide at different speeds, with subtle depth and sheen. */
internal fun DrawScope.waves(palette: List<Color>, target: Rect, t: Double, alpha: Float) {
    val skyTop = mixColor(palette.last(), Color.Black, 0.36f, alpha)
    val skyBottom = mixColor(palette.first(), Color.Black, 0.14f, alpha)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(skyTop, skyBottom),
            startY = target.top,
            endY = target.bottom,
        ),
        topLeft = target.topLeft,
        size = target.size,
    )

    val path = Path()
    val w = target.width
    val h = target.height
    for (layer in 0 until WAVE_LAYERS) {
        val depth = layer.toFloat() / (WAVE_LAYERS - 1).coerceAtLeast(1)
        val baseY = target.top + h * (0.36f + depth * 0.44f)
        val amp = h * (0.048f - depth * 0.006f)
        val freq = 1.2 + layer * 0.30
        val speed = (0.32 + layer * 0.14) * if (layer % 2 == 0) 1.0 else -1.0
        val phase = layer * 1.47
        val layerColor = mixColor(
            paletteColor(palette, layer.toFloat() / WAVE_LAYERS),
            Color.Black,
            0.06f + depth * 0.24f,
        )

        path.reset()
        for (step in 0..WAVE_STEPS) {
            val u = step.toFloat() / WAVE_STEPS
            val x = target.left + w * u
            val wave = sin(u * freq * PI * 2.0 + t * speed + phase) * 0.80 +
                sin(u * (freq * 1.45) * PI * 2.0 - t * speed * 0.55 + phase * 0.7) * 0.20
            val y = baseY + (wave * amp).toFloat()
            if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.lineTo(target.right, target.bottom)
        path.lineTo(target.left, target.bottom)
        path.close()

        drawPath(path, color = layerColor.copy(alpha = (0.86f + depth * 0.10f) * alpha))
        drawPath(
            path,
            color = mixColor(layerColor, Color.White, 0.30f, 0.18f * alpha),
            style = Stroke(width = max(1.5f, h * 0.002f)),
        )
    }
}

private const val AURORA_SPOTS = 5
private const val AURORA_DETAIL = 96

/** Soft radial-gradient light spots rendered at low resolution and upscaled smoothly. */
internal fun DrawScope.aurora(palette: List<Color>, target: Rect, t: Double, alpha: Float) {
    val scale = AURORA_DETAIL.toFloat() / max(target.width, target.height).coerceAtLeast(1f)
    val bw = (target.width * scale).roundToInt().coerceAtLeast(8)
    val bh = (target.height * scale).roundToInt().coerceAtLeast(8)
    val low = androidx.compose.ui.graphics.ImageBitmap(bw, bh)
    val canvas = androidx.compose.ui.graphics.Canvas(low)
    val localScope = androidx.compose.ui.graphics.drawscope.CanvasDrawScope()
    val sizeLow = androidx.compose.ui.geometry.Size(bw.toFloat(), bh.toFloat())
    localScope.draw(this, layoutDirection, canvas, sizeLow) {
        val baseTop = mixColor(palette.first(), Color.Black, 0.56f, 1f)
        val baseBottom = mixColor(palette.last(), Color.Black, 0.44f, 1f)
        drawRect(
            brush = Brush.verticalGradient(listOf(baseTop, baseBottom)),
            size = sizeLow,
        )
        val baseRadius = max(bw, bh) * 0.54f
        for (i in 0 until AURORA_SPOTS) {
            val fi = i.toDouble()
            val cx = bw * (0.5f + 0.36f * sin(t * (0.24 + fi * 0.05) + fi * 1.15).toFloat())
            val cy = bh * (0.5f + 0.34f * cos(t * (0.19 + fi * 0.04) + fi * 1.72).toFloat())
            val r = baseRadius * (0.78f + 0.22f * sin(t * (0.31 + fi * 0.07) + fi * 2.1).toFloat())
            val tint = palette[i % palette.size]
            val center = Offset(cx, cy)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        tint.copy(alpha = 0.62f),
                        tint.copy(alpha = 0.22f),
                        tint.copy(alpha = 0f),
                    ),
                    center = center,
                    radius = r,
                ),
                radius = r,
                center = center,
            )
        }
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.28f)),
                center = Offset(bw / 2f, bh / 2f),
                radius = max(bw, bh) * 0.85f,
            ),
            size = sizeLow,
        )
    }
    image(low, target, alpha = alpha)
}
