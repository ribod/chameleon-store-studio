package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import dev.ribod.storestudio.video.model.EffectItem
import dev.ribod.storestudio.video.model.EffectStyle
import dev.ribod.storestudio.video.model.EffectTrack
import dev.ribod.storestudio.video.model.ShapeEnter
import dev.ribod.storestudio.video.model.ShapeItem
import dev.ribod.storestudio.video.model.ShapeTrack
import dev.ribod.storestudio.video.model.TimedItem
import dev.ribod.storestudio.video.model.easeOut
import dev.ribod.storestudio.video.model.overshoot
import dev.ribod.storestudio.video.model.smoothstep
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

private fun TimedItem.isOn(t: Double) = t >= start - 1e-6 && t < end - 1e-6

internal fun DrawScope.shapes(video: VideoPainter, track: ShapeTrack, t: Double) {
    val (width, height) = track.viewport
    val pose = video.timeline.placed(track.camera, emptyList(), t)
    val scale = (pose.size * size.width / width).toFloat()
    onPhone(pose, 0.0) {
        withTransform({
            scale(scale, scale, Offset.Zero)
            translate((-pose.focusX * width).toFloat(), (-pose.focusY * height).toFloat())
        }) {
            track.items.filter { it.isOn(t) }.forEach { shape(video, it, t) }
        }
    }
}

private fun DrawScope.shape(video: VideoPainter, item: ShapeItem, t: Double) {
    val path = video.path(item.path) ?: return
    val progress = (t - item.start) / item.enterLength.coerceAtLeast(1e-6)
    val bounds = path.getBounds()
    val up = item.enter == ShapeEnter.GROW_UP
    val grown = when (item.enter) {
        ShapeEnter.GROW -> overshoot(progress, 1.7)
        ShapeEnter.GROW_UP -> overshoot(progress, 1.1)
        else -> 1.0
    }.toFloat().coerceAtLeast(0.001f)
    val pivot = item.pivot?.let { (x, y) -> Offset(x.toFloat(), y.toFloat()) }
        ?: if (up) bounds.bottomCenter else bounds.center
    val alpha = if (item.enter == ShapeEnter.FADE) smoothstep(progress).toFloat() else 1f
    withTransform({ scale(if (up) 1f else grown, grown, pivot) }) {
        drawPath(path, color(item.color), alpha)
    }
}

internal fun DrawScope.effects(video: VideoPainter, track: EffectTrack, t: Double) =
    track.items.filter { it.isOn(t) }.forEach { item ->
        when (item.style) {
            EffectStyle.RINGS -> rings(item, t - item.start)
            EffectStyle.CONFETTI -> confetti(video, item, t - item.start)
        }
    }

private fun DrawScope.rings(item: EffectItem, elapsed: Double) {
    val width = size.width
    val length = item.end - item.start
    for (ring in 0..1) {
        val delay = ring * 0.12 * length
        val progress = (elapsed - delay) / (length - delay)
        if (progress < 0) continue
        drawCircle(
            color = color(item.colors[ring % item.colors.size]),
            radius = ((0.22 + 0.83 * easeOut(progress)) * width).toFloat(),
            center = Offset((item.x * width).toFloat(), (item.y * size.height).toFloat()),
            alpha = (0.55 * (1 - progress)).coerceIn(0.0, 1.0).toFloat(),
            style = Stroke(((item.size ?: 0.0074) * width).toFloat()),
        )
    }
}

private const val PIECES = 64
private val RECTANGLE = Path().apply { addRect(Rect(0f, 0f, 10f, 24f)) }

private fun DrawScope.confetti(video: VideoPainter, item: EffectItem, d: Double) {
    val width = size.width
    val length = item.end - item.start
    val shapes = item.paths.mapNotNull(video::path).ifEmpty { listOf(RECTANGLE) }
    val longest = shapes.maxOf { maxOf(it.getBounds().width, it.getBounds().height) }
    val unit = (item.size ?: 0.05) * width / longest
    val alpha = 1 - smoothstep((d / length - 0.6) / 0.4)
    val drag = (1 - exp(-3.2 * d)) / 3.2
    for (i in 0 until PIECES) {
        // Always the same numbers for the same piece, or every frame would be another explosion
        val random = Random((item.start * 1000).toInt() + i * 7919)
        val angle = random.nextDouble() * 2 * PI
        val speed = 0.46 + 1.02 * random.nextDouble()
        val scale = unit * (0.65 + 0.7 * random.nextDouble())
        val turn = (random.nextDouble() - 0.5) * 14 * d
        val flip = cos(d * (4 + 5 * random.nextDouble()))
        val x = item.x * width + cos(angle) * speed * drag * width
        val y = item.y * size.height +
            ((sin(angle) * speed - 0.23) * drag + 0.39 * d * d) * width
        val shape = shapes[i % shapes.size]
        val middle = shape.getBounds().center
        withTransform({
            translate(x.toFloat(), y.toFloat())
            rotate((turn * 180 / PI).toFloat(), Offset.Zero)
            scale((scale * flip).toFloat(), scale.toFloat(), Offset.Zero)
            translate(-middle.x, -middle.y)
        }) {
            drawPath(shape, color(item.colors[i % item.colors.size]), alpha.toFloat())
        }
    }
}

/** Shapes whose path cannot be read, by the id of the element. */
internal fun VideoPainter.brokenPaths(): List<String> = project.tracks.flatMap { track ->
    when (track) {
        is ShapeTrack -> track.items.filter { path(it.path) == null }.map { it.id }
        is EffectTrack -> track.items.filter { it.paths.any { p -> path(p) == null } }.map { it.id }
        else -> emptyList()
    }
}
