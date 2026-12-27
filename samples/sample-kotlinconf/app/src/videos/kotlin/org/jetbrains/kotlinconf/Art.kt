package org.jetbrains.kotlinconf

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import org.jetbrains.kotlinconf.app.conferenceSessions
import org.jetbrains.kotlinconf.theme.KotlinConfTheme
import org.jetbrains.kotlinconf.ui.component.SessionCard
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// Pictures made only for the videos: normal Compose, drawn frame by frame over nothing.

private val Violet = Color(0xFF8F5CFF)
private val Coral = Color(0xFFFF6F91)
private val Sky = Color(0xFF52D6FF)

/** Seconds since the picture began, from the clock of the recording. */
@Composable
private fun seconds(): State<Float> = produceState(0f) {
    val start = withFrameNanos { it }
    while (true) withFrameNanos { value = (it - start) / 1e9f }
}

private fun settle(t: Float): Float {
    val p = t.coerceIn(0f, 1f) - 1
    return 1 + 2.7f * p.pow(3) + 1.7f * p.pow(2)
}

/** Bars that jump up one after another and a line that joins them. */
@Composable
fun ChartArt() {
    val time = seconds()
    val values = listOf(0.22f, 0.34f, 0.3f, 0.48f, 0.56f, 0.72f, 0.94f)
    Canvas(Modifier.fillMaxSize()) {
        val t = time.value
        val step = size.width / values.size
        val floor = size.height * 0.96f
        val points = values.mapIndexed { i, value ->
            val grown = settle((t - i * 0.12f) / 0.6f) * value * size.height * 0.8f
            val color = lerp(Violet, Coral, i / 6f)
            drawRoundRect(
                Brush.verticalGradient(
                    listOf(color, color.copy(alpha = 0.35f)),
                    floor - grown,
                    floor,
                ),
                Offset(step * (i + 0.18f), floor - grown),
                Size(step * 0.64f, grown.coerceAtLeast(0f)),
                CornerRadius(step * 0.18f),
            )
            Offset(step * (i + 0.5f), floor - value * size.height * 0.8f - step * 0.32f)
        }
        val line = Path().apply {
            moveTo(points[0].x, points[0].y)
            points.zipWithNext { a, b ->
                val middle = (a.x + b.x) / 2
                cubicTo(middle, a.y, middle, b.y, b.x, b.y)
            }
        }
        val measure = PathMeasure().apply { setPath(line, false) }
        val drawn = ((t - 0.9f) / 1.1f).coerceIn(0f, 1f)
        if (drawn == 0f) return@Canvas
        val part = Path().also { measure.getSegment(0f, measure.length * drawn, it, true) }
        drawPath(part, Color.White, style = Stroke(9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val head = measure.getPosition(measure.length * drawn)
        drawCircle(Color.White.copy(alpha = 0.25f), 30f + 8f * sin(t * 6), head)
        drawCircle(Color.White, 15f, head)
    }
}

/** 900 points on a ball that turns, with the far ones smaller and darker. */
@Composable
fun GlobeArt() {
    val time = seconds()
    Canvas(Modifier.fillMaxSize()) {
        val t = time.value
        val open = settle(t / 1.1f)
        val radius = size.minDimension * 0.42f * open
        val tilt = 0.42f
        repeat(900) { i ->
            val y = 1 - 2 * (i + 0.5f) / 900
            val ring = sqrt(1 - y * y)
            val turn = (i * PI * (3 - sqrt(5.0))).toFloat() + t * 0.55f
            val x = cos(turn) * ring
            val z = sin(turn) * ring
            val y2 = y * cos(tilt) - z * sin(tilt)
            val z2 = y * sin(tilt) + z * cos(tilt)
            // A wave that runs over the ball
            val wave = 1 + 0.07f * sin(4 * y + 3 * t)
            val near = (z2 + 1) / 2
            val color = lerp(Violet, Sky, (y + 1) / 2)
            drawCircle(
                color.copy(alpha = 0.12f + 0.88f * near),
                (1.4f + 6.5f * near * near) * open.coerceAtLeast(0f),
                center + Offset(x * radius * wave, y2 * radius * wave),
            )
        }
    }
}

/** A thousand sparks that come from everywhere and make the bookmark of the app. */
@Composable
fun BookmarkArt() {
    val time = seconds()
    val random = Random(7)
    val sparks = List(1000) { Triple(random.nextFloat(), random.nextFloat() * 6.28f, random.nextFloat()) }
    Canvas(Modifier.fillMaxSize()) {
        val t = time.value
        val s = size.minDimension
        val shape = Path().apply {
            moveTo(center.x - s * 0.24f, center.y - s * 0.36f)
            lineTo(center.x + s * 0.24f, center.y - s * 0.36f)
            lineTo(center.x + s * 0.24f, center.y + s * 0.36f)
            lineTo(center.x, center.y + s * 0.16f)
            lineTo(center.x - s * 0.24f, center.y + s * 0.36f)
            close()
        }
        val measure = PathMeasure().apply { setPath(shape, true) }
        val filled = ((t - 1.7f) / 0.5f).coerceIn(0f, 1f)
        if (filled > 0) {
            drawPath(shape, Brush.linearGradient(listOf(Violet, Coral)), alpha = filled)
        }
        sparks.forEachIndexed { i, (place, angle, speed) ->
            val p = ((t - speed * 0.7f) / 1.1f).coerceIn(0f, 1f)
            val arrived = 1 - (1 - p).pow(3)
            val target = measure.getPosition(measure.length * i / sparks.size)
            val from = center + Offset(cos(angle + 2 * (1 - arrived)), sin(angle + 2 * (1 - arrived))) *
                (s * (0.35f + 0.5f * place))
            val shake = Offset(sin(t * 5 + i), cos(t * 4 + i)) * (s * 0.004f)
            drawCircle(
                lerp(Sky, Color.White, arrived).copy(alpha = p.coerceAtMost(1f)),
                s * (0.002f + 0.004f * place),
                from + (target - from) * arrived + shake,
            )
        }
    }
}

/** Real cards of the app, opened like a hand of playing cards. */
@Composable
fun CardsArt() {
    val time = seconds()
    KotlinConfTheme {
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            conferenceSessions().take(5).forEachIndexed { i, session ->
                SessionCard(
                    session,
                    Modifier.width(280.dp).graphicsLayer {
                        scaleX = 0.72f
                        scaleY = 0.72f
                        val open = settle((time.value - 0.2f - i * 0.05f) / 0.9f)
                        val place = i - 2f
                        rotationZ = place * 11f * open
                        translationX = place * 44.dp.toPx() * open
                        translationY = (place * 34 * open + 5 * sin(time.value * 2 + i)).dp.toPx()
                        rotationY = -14f * sin(time.value * 1.1f)
                        cameraDistance = 14f
                        shadowElevation = 18.dp.toPx()
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
                        clip = true
                    },
                )
            }
        }
    }
}
