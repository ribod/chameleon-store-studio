package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import dev.ribod.storestudio.video.model.MediaMotion
import kotlin.math.pow
import kotlin.math.sin

/** A moving picture made with [colors], which are two or more, over [target]. */
internal fun DrawScope.background(
    motion: MediaMotion,
    colors: List<Color>,
    target: Rect,
    t: Double,
    alpha: Float,
) {
    if (alpha <= 0.002f || colors.isEmpty()) return
    val palette = if (colors.size >= 2) colors else listOf(colors[0], colors[0])
    when (motion) {
        MediaMotion.FOLDS -> folds(palette[0], palette[1], target, t, alpha)

        MediaMotion.STILL -> Unit

        else -> clipRect(target.left, target.top, target.right, target.bottom) {
            when (motion) {
                MediaMotion.WAVES -> waves(palette, target, t, alpha)
                MediaMotion.AURORA -> aurora(palette, target, t, alpha)
                MediaMotion.DOTS -> dots(palette, target, t, alpha)
                MediaMotion.GRID -> grid(palette, target, t, alpha)
                MediaMotion.STARS -> stars(palette, target, t, alpha)
                MediaMotion.BUBBLES -> bubbles(palette, target, t, alpha)
                MediaMotion.RAYS -> rays(palette, target, t, alpha)
                MediaMotion.FOLDS, MediaMotion.STILL -> Unit
            }
        }
    }
}

/** Light that goes from [inside] in [center] to [outside] at [radius]. */
internal fun DrawScope.glow(center: Offset, radius: Float, inside: Color, outside: Color) =
    drawCircle(Brush.radialGradient(listOf(inside, outside), center, radius), radius, center)

/** Linearly mixes [a] and [b] by [f] in [0, 1]. */
internal fun mixColor(a: Color, b: Color, f: Float, alpha: Float = 1f): Color {
    val k = f.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * k,
        green = a.green + (b.green - a.green) * k,
        blue = a.blue + (b.blue - a.blue) * k,
        alpha = (a.alpha + (b.alpha - a.alpha) * k) * alpha,
    )
}

/** Smooth cyclic colour pick across every colour in [palette]. */
internal fun paletteColor(palette: List<Color>, fraction: Float, alpha: Float = 1f): Color {
    val n = palette.size
    val wrapped = ((fraction % 1f) + 1f) % 1f
    val scaled = wrapped * n
    val idx = scaled.toInt().coerceIn(0, n - 1)
    val next = (idx + 1) % n
    return mixColor(palette[idx], palette[next], scaled - idx, alpha)
}

/** Deterministic pseudo-random float in [0, 1) from integer [seed]. */
internal fun hashUnit(seed: Int): Float {
    var x = seed * 374761393 + 668265263
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return ((x and 0x7FFFFFFF).toDouble() / 0x80000000.toDouble()).toFloat()
}

private const val COLUMNS = 40
private const val ROWS = 72

/** Light over folds of cloth: a small mesh whose colours the canvas blends. */
private fun DrawScope.folds(light: Color, dark: Color, target: Rect, t: Double, alpha: Float) {
    val points = ArrayList<Offset>((COLUMNS + 1) * (ROWS + 1))
    val colors = ArrayList<Color>((COLUMNS + 1) * (ROWS + 1))
    for (row in 0..ROWS) {
        for (column in 0..COLUMNS) {
            val u = column.toDouble() / COLUMNS
            val v = row.toDouble() / ROWS * target.height / target.width
            val q = u * 1.9 + v * 1.15 + 0.38 * sin(v * 2.3 + t * 0.55) +
                0.24 * sin(u * 3.1 - t * 0.7)
            val fold = 0.5 + 0.5 * sin(q * 4.2 + t * 0.45)
            val sheen = (0.5 + 0.5 * sin(q * 4.2 + t * 0.45 + 0.9)).pow(9) * 0.176
            fun mix(from: Float, to: Float) =
                (from + (to - from) * fold + sheen).coerceIn(0.0, 1.0).toFloat()
            points += Offset(
                target.left + target.width * column / COLUMNS,
                target.top + target.height * row / ROWS,
            )
            colors += Color(
                mix(dark.red, light.red),
                mix(dark.green, light.green),
                mix(dark.blue, light.blue),
                alpha,
            )
        }
    }
    drawContext.canvas.drawVertices(
        Vertices(VertexMode.Triangles, points, points, colors, FOLD_TRIANGLES),
        BlendMode.Dst,
        Paint(),
    )
}

private val FOLD_TRIANGLES = buildList {
    for (row in 0 until ROWS) {
        for (column in 0 until COLUMNS) {
            val a = row * (COLUMNS + 1) + column
            val b = a + COLUMNS + 1
            addAll(listOf(a, a + 1, b, a + 1, b + 1, b))
        }
    }
}
