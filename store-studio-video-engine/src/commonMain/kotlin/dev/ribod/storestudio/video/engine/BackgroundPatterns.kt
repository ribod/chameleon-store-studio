package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** A field of dots with a calm diagonal wave of size and brightness running through it. */
internal fun DrawScope.dots(palette: List<Color>, target: Rect, t: Double, alpha: Float) {
    val bgTop = mixColor(palette.first(), Color.Black, 0.52f, alpha)
    val bgBottom = mixColor(palette.last(), Color.Black, 0.36f, alpha)
    val back = Brush.linearGradient(listOf(bgTop, bgBottom), target.topLeft, target.bottomRight)
    drawRect(back, target.topLeft, target.size)

    val minSide = min(target.width, target.height)
    val spacing = (minSide / 16f).coerceAtLeast(18f)
    val cols = (target.width / spacing).roundToInt().coerceAtLeast(4)
    val rows = (target.height / spacing).roundToInt().coerceAtLeast(4)
    val stepX = target.width / cols
    val stepY = target.height / rows
    val maxR = min(stepX, stepY) * 0.28f
    val minR = maxR * 0.22f

    for (row in 0..rows) {
        val v = row.toFloat() / rows
        val y = target.top + row * stepY
        for (col in 0..cols) {
            val u = col.toFloat() / cols
            val x = target.left + col * stepX
            val wave = 0.5 + 0.5 * sin((u * 1.4 + v * 1.1) * PI * 2.0 - t * 1.35)
            val shimmer = wave * wave
            val r = minR + (maxR - minR) * shimmer.toFloat()
            val dotColor = paletteColor(
                palette,
                u * 0.6f + v * 0.4f + (t * 0.08).toFloat(),
                alpha = (0.20f + 0.58f * shimmer.toFloat()) * alpha,
            )
            drawCircle(color = dotColor, radius = r, center = Offset(x, y))
        }
    }
}

private const val GRID_DEPTH_LINES = 14
private const val GRID_COLUMN_LINES = 14

/** Perspective floor of lines moving steadily toward the viewer under a calm sky. */
internal fun DrawScope.grid(palette: List<Color>, target: Rect, t: Double, alpha: Float) {
    val w = target.width
    val h = target.height
    val horizonY = target.top + h * 0.44f
    val floorH = target.bottom - horizonY

    // Sky above the horizon stays calm for readable white text.
    val skyTop = mixColor(palette.last(), Color.Black, 0.68f, alpha)
    val skyHorizon = mixColor(palette.first(), Color.Black, 0.30f, alpha)
    val sky = Brush.verticalGradient(listOf(skyTop, skyHorizon), target.top, horizonY)
    drawRect(sky, target.topLeft, target.size.copy(height = horizonY - target.top))

    val floorTop = mixColor(palette.first(), Color.Black, 0.58f, alpha)
    val floorBottom = mixColor(palette.last(), Color.Black, 0.42f, alpha)
    val floor = Brush.verticalGradient(listOf(floorTop, floorBottom), horizonY, target.bottom)
    drawRect(floor, Offset(target.left, horizonY), target.size.copy(height = floorH))

    // Soft horizon glow.
    glow(
        Offset(target.center.x, horizonY),
        max(w, h) * 0.42f,
        palette[0].copy(alpha = 0.42f * alpha),
        palette[0].copy(alpha = 0f),
    )

    val strokeW = max(1.2f, min(w, h) * 0.0022f)
    val centerX = target.center.x
    // Vertical perspective lines fanning from vanishing point.
    for (i in -GRID_COLUMN_LINES..GRID_COLUMN_LINES) {
        val ratio = i.toFloat() / GRID_COLUMN_LINES
        val bottomX = centerX + ratio * w * 1.45f
        val topX = centerX + ratio * w * 0.06f
        val lineColor = paletteColor(palette, 0.5f + ratio * 0.5f, 0.46f * alpha)
        drawLine(
            color = lineColor,
            start = Offset(topX, horizonY),
            end = Offset(bottomX, target.bottom),
            strokeWidth = strokeW,
        )
    }

    // Horizontal lines scrolling smoothly toward the viewer.
    val scroll = (t * 0.28) % 1.0
    for (i in 0 until GRID_DEPTH_LINES) {
        val z = ((i.toDouble() / GRID_DEPTH_LINES) + scroll) % 1.0
        val y = horizonY + (z.pow(2.15) * floorH).toFloat()
        val lineAlpha = (0.08f + 0.62f * z.toFloat()) * alpha
        val lineColor = paletteColor(palette, (i.toFloat() / GRID_DEPTH_LINES), lineAlpha)
        drawLine(
            color = lineColor,
            start = Offset(target.left, y),
            end = Offset(target.right, y),
            strokeWidth = strokeW * (0.7f + 0.9f * z.toFloat()),
        )
    }
}
