package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import dev.ribod.storestudio.video.model.MediaEnter
import dev.ribod.storestudio.video.model.MediaItem
import dev.ribod.storestudio.video.model.MediaMotion
import dev.ribod.storestudio.video.model.MediaTrack
import dev.ribod.storestudio.video.model.smoothstep
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

internal fun DrawScope.media(video: VideoPainter, track: MediaTrack, t: Double) {
    // Every item on screen paints, so one can enter over the one that is leaving
    track.items.filter { t >= it.start - 1e-6 && t < it.end - 1e-6 }.forEach { item ->
        val progress = smoothstep((t - item.start) / item.enterLength.coerceAtLeast(1e-6))
        val alpha = item.opacity * if (item.enter == MediaEnter.FADE) progress else 1.0
        if (item.enter == MediaEnter.CIRCLE && progress < 1) {
            val radius =
                hypot(size.width, size.height) / 2 * 1.14f * (1 - progress).pow(1.2).toFloat()
            val outside = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, size))
                addOval(Rect(center, radius))
            }
            clipPath(outside) { medium(video, item, t, alpha.toFloat()) }
        } else {
            medium(video, item, t, alpha.toFloat())
        }
    }
}

private fun DrawScope.medium(video: VideoPainter, item: MediaItem, t: Double, alpha: Float) {
    val target = item.box?.let {
        Rect(
            Offset((it.x * size.width).toFloat(), (it.y * size.height).toFloat()),
            Size((it.width * size.width).toFloat(), (it.height * size.height).toFloat()),
        )
    } ?: Rect(Offset.Zero, size)
    item.color?.let { drawRect(color(it), target.topLeft, target.size, alpha) }
    item.shader?.let { return shader(video, item, it, target, t - item.start, alpha) }
    item.colors?.takeIf { item.motion != MediaMotion.STILL }?.let { colors ->
        return background(item.motion, colors.map(::color), target, t, alpha)
    }
    item.colors?.let {
        val brush = Brush.linearGradient(it.map(::color), target.topLeft, target.bottomRight)
        drawRect(brush, target.topLeft, target.size, alpha)
    }
    val zoom = (1 + item.drift * (t - item.start) / (item.end - item.start)).toFloat()
    val source = item.clip?.let { video.source(it, item.from, item.start, item.speed, t) }
    val inside = source?.let { (path, _) -> video.video(path) }
    if (inside != null) return nested(inside, target, zoom, alpha, source.second)
    val picture = when {
        item.image != null -> video.assets.image(video.timeline.resolve(item.image!!))
        item.clip != null -> source?.let { (path, second) -> video.assets.clip(path, second) }
        else -> null
    } ?: return
    cover(picture, target, zoom, alpha)
}

/** Another video drawn in place, so it stays sharp at any size. It holds its last frame. */
private fun DrawScope.nested(
    video: VideoPainter,
    target: Rect,
    zoom: Float,
    alpha: Float,
    second: Double,
) {
    val project = video.project
    val scale = maxOf(target.width / project.width, target.height / project.height) * zoom
    val place = Rect(target.center, 0f).inflateTo(project.width * scale, project.height * scale)
    val last = project.duration - 1.0 / project.fps
    faded(alpha.toDouble()) {
        clipRect(target.left, target.top, target.right, target.bottom) {
            inset(place.left, place.top, size.width - place.right, size.height - place.bottom) {
                with(video) { paint(second.coerceAtMost(last)) }
            }
        }
    }
}

private fun Rect.inflateTo(width: Float, height: Float) =
    Rect(center.x - width / 2, center.y - height / 2, center.x + width / 2, center.y + height / 2)
