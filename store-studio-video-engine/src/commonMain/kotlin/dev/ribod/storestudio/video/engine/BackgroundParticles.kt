package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val STAR_COUNT = 96

/** Points that fly smoothly outward from the centre with subtle depth trails. */
internal fun DrawScope.stars(palette: List<Color>, target: Rect, t: Double, alpha: Float) {
    val bgTop = mixColor(palette.last(), Color.Black, 0.72f, alpha)
    val bgBottom = mixColor(palette.first(), Color.Black, 0.56f, alpha)
    val far = max(target.width, target.height) * 0.78f
    val back = Brush.radialGradient(listOf(bgBottom, bgTop), target.center, far)
    drawRect(back, target.topLeft, target.size)

    val center = target.center
    val maxDist = hypot(target.width, target.height) * 0.56f
    val maxSize = min(target.width, target.height) * 0.0068f
    for (i in 0 until STAR_COUNT) {
        val angle = hashUnit(i * 17 + 3) * PI.toFloat() * 2f
        val speed = 0.14 + hashUnit(i * 29 + 7) * 0.22
        val phase = hashUnit(i * 43 + 11).toDouble()
        val z = ((phase + t * speed) % 1.0).toFloat()
        val dist = z * z * maxDist
        val dx = cos(angle)
        val dy = sin(angle)
        val head = Offset(center.x + dx * dist, center.y + dy * dist)
        val tailDist = (dist - z * z * maxDist * 0.09f).coerceAtLeast(0f)
        val tail = Offset(center.x + dx * tailDist, center.y + dy * tailDist)
        val starAlpha = ((z * 1.15f).coerceIn(0f, 1f) * 0.85f) * alpha
        val c = palette[i % palette.size].copy(alpha = starAlpha)
        val radius = max(1.1f, maxSize * (0.28f + z * 0.95f))

        drawLine(
            color = c.copy(alpha = starAlpha * 0.45f),
            start = tail,
            end = head,
            strokeWidth = radius * 0.85f,
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = mixColor(c, Color.White, 0.35f, starAlpha),
            radius = radius,
            center = head,
        )
    }
}

private const val BUBBLE_COUNT = 22

/** Soft translucent circles that rise calmly with gentle side-to-side sway. */
internal fun DrawScope.bubbles(palette: List<Color>, target: Rect, t: Double, alpha: Float) {
    val bgTop = mixColor(palette.first(), Color.Black, 0.42f, alpha)
    val bgBottom = mixColor(palette.last(), Color.Black, 0.24f, alpha)
    val back = Brush.verticalGradient(listOf(bgTop, bgBottom), target.top, target.bottom)
    drawRect(back, target.topLeft, target.size)

    val w = target.width
    val h = target.height
    val minSide = min(w, h)
    for (i in 0 until BUBBLE_COUNT) {
        val baseX = hashUnit(i * 31 + 5)
        val speed = 0.055 + hashUnit(i * 37 + 13) * 0.065
        val phase = hashUnit(i * 53 + 19).toDouble()
        val progress = ((phase + t * speed) % 1.0).toFloat()
        val radius = minSide * (0.045f + hashUnit(i * 61 + 23) * 0.11f)
        val sway = sin(t * (0.45 + hashUnit(i * 7 + 1) * 0.4) + i * 1.9).toFloat() * minSide * 0.04f
        val cx = target.left + baseX * w + sway
        val cy = target.bottom + radius - progress * (h + radius * 2.4f)
        val edgeFade = (sin(progress * PI.toFloat()).coerceIn(0f, 1f))
        val tint = palette[i % palette.size]
        val center = Offset(cx, cy)
        val bAlpha = (0.28f + 0.30f * edgeFade) * alpha
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    mixColor(tint, Color.White, 0.30f, 0.18f * bAlpha),
                    tint.copy(alpha = 0.55f * bAlpha),
                    tint.copy(alpha = 0.04f * bAlpha),
                ),
                center = Offset(cx - radius * 0.28f, cy - radius * 0.28f),
                radius = radius * 1.25f,
            ),
            radius = radius,
            center = center,
        )
        drawCircle(
            color = mixColor(tint, Color.White, 0.45f, 0.26f * bAlpha),
            radius = radius,
            center = center,
            style = Stroke(width = max(1f, minSide * 0.002f)),
        )
    }
}

private const val RAY_COUNT = 12

/** Soft wedges of light that turn slowly around the centre. */
internal fun DrawScope.rays(palette: List<Color>, target: Rect, t: Double, alpha: Float) {
    val bgCenter = mixColor(palette.first(), Color.Black, 0.18f, alpha)
    val bgEdge = mixColor(palette.last(), Color.Black, 0.58f, alpha)
    val reach = hypot(target.width, target.height) * 0.72f
    val center = target.center
    val back = Brush.radialGradient(listOf(bgCenter, bgEdge), center, reach)
    drawRect(back, target.topLeft, target.size)

    val path = Path()
    val turn = t * 0.12
    val wedgeAngle = (PI * 2.0 / RAY_COUNT) * 0.44
    for (i in 0 until RAY_COUNT) {
        val a0 = turn + i * (PI * 2.0 / RAY_COUNT)
        val a1 = a0 + wedgeAngle
        path.reset()
        path.moveTo(center.x, center.y)
        path.lineTo(center.x + (cos(a0) * reach).toFloat(), center.y + (sin(a0) * reach).toFloat())
        path.lineTo(center.x + (cos(a1) * reach).toFloat(), center.y + (sin(a1) * reach).toFloat())
        path.close()
        val tint = palette[i % palette.size]
        drawPath(
            path = path,
            brush = Brush.radialGradient(
                colors = listOf(
                    mixColor(tint, Color.White, 0.24f, 0.36f * alpha),
                    tint.copy(alpha = 0.16f * alpha),
                    tint.copy(alpha = 0f),
                ),
                center = center,
                radius = reach,
            ),
        )
    }

    glow(
        center,
        min(target.width, target.height) * 0.38f,
        mixColor(palette.first(), Color.White, 0.28f, 0.34f * alpha),
        palette.first().copy(alpha = 0f),
    )
}
