package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import dev.ribod.storestudio.video.model.ClipTime
import dev.ribod.storestudio.video.model.DeviceFrame
import dev.ribod.storestudio.video.model.DeviceTrack
import dev.ribod.storestudio.video.model.Pose
import dev.ribod.storestudio.video.model.ScreenItem

private const val DEFAULT_ASPECT = 2400f / 1080

private val Metal = listOf(0xFF8A919B, 0xFF3A3F47, 0xFF9BA2AC, 0xFF2A2E35).map { Color(it) }

/** The phone of a track at an instant: where it is and what it shows. */
internal class Phone(
    val pose: Pose,
    val item: ScreenItem,
    val picture: ImageBitmap?,
    val frame: DeviceFrame,
    width: Float,
) {
    private val w = (pose.size * width).toFloat()
    private val h = w * (picture?.let { it.height.toFloat() / it.width } ?: DEFAULT_ASPECT)

    /** The screen, measured from the focused place. */
    val screen = Rect(
        Offset((-pose.focusX * w).toFloat(), (-pose.focusY * h).toFloat()),
        Size(w, h),
    )
}

internal fun VideoPainter.clipFrame(
    clip: String,
    from: ClipTime,
    start: Double,
    speed: Double,
    t: Double,
): ImageBitmap? = source(clip, from, start, speed, t)?.let { (path, second) ->
    assets.clip(path, second)
}

internal fun phoneAt(video: VideoPainter, track: DeviceTrack, t: Double, size: Size): Phone? {
    val item = video.timeline.active(track.items, t) ?: return null
    val picture = video.clipFrame(item.clip, item.from, item.start, item.speed, t)
    val frame = video.timeline.frame(track, item)
    val pose = video.timeline.pose(track, t)
    val whole = track.fit?.let { fit ->
        val aspect = picture?.let { it.height.toFloat() / it.width } ?: DEFAULT_ASPECT
        fit * frame.look.widest(size, aspect)
    }
    return Phone(pose.copy(size = pose.size * (whole ?: 1.0)), item, picture, frame, size.width)
}

/** The widest [item] is seen, when its clip is [aspect] times as high as it is wide. */
internal fun VideoPainter.widest(
    track: DeviceTrack,
    item: ScreenItem,
    size: Size,
    aspect: Float,
): Float {
    val whole = track.fit?.let { it * timeline.frame(track, item).look.widest(size, aspect) } ?: 1.0
    val steps = ((item.end - item.start) / 0.1).toInt()
    return (0..steps).maxOf {
        timeline.pose(track, item.start + it * 0.1).size * whole * size.width
    }.toFloat()
}

internal fun DrawScope.phone(video: VideoPainter, track: DeviceTrack, t: Double) {
    val phone = phoneAt(video, track, t, size) ?: return
    val screen = phone.screen
    val look = phone.frame.look
    val dp = look.dp(screen)
    val unit = minOf(screen.width, screen.height)
    val body = screen.inflate(look.bezel * dp).let { it.copy(top = it.top - look.header * dp) }
    // A screen that fills the video has the corners of the video
    val corner = if (phone.frame == DeviceFrame.NONE && unit >= size.width) 0f else look.corner * dp
    val radius = corner + look.bezel * dp
    val back = (-look.thickness * dp).toDouble()
    if (phone.frame.isWatch) onPhone(phone.pose, back) { strap(body, dp) }
    if (phone.frame == DeviceFrame.TV) onPhone(phone.pose, back) { stand(body, dp) }
    onPhone(phone.pose, back) {
        with(video.shadows) { shadow(body, radius, 0.13f * unit, 0.08f * unit, alpha = 0.5f) }
    }
    val metal = Brush.linearGradient(Metal, body.topLeft, body.bottomRight)
    for (layer in if (back < 0) 6 downTo 0 else IntRange.EMPTY) {
        onPhone(phone.pose, back * layer / 6) {
            // Only the edge shows; filling every layer would cost seven more screens
            val edge = 0.012f * unit
            drawPath(
                roundRect(body.deflate(edge / 2), radius - edge / 2),
                metal,
                style = Stroke(edge),
            )
        }
    }
    onPhone(phone.pose, 0.001 * unit) {
        if (phone.frame == DeviceFrame.XR) panelEdge(screen, corner, dp)
        if (look.bezel > 0) {
            rim(body, radius, 0f, 0xFFC9CED6)
            rim(body, radius, 0.0058f * unit, 0xFF4A5059)
            rim(body, radius, 0.0104f * unit, 0xFF07080A)
        }
        if (phone.frame == DeviceFrame.LAPTOP) laptopBase(body, dp)
        if (look.header > 0) windowBar(phone.frame, screen, dp)
        val top = if (look.header > 0) 0f else corner
        clipPath(cornered(screen, top, corner)) {
            phone.picture?.let { image(it, screen) }
            if (track.hole) camera(phone.frame, screen, dp)
            track.statusBar?.takeUnless { look.computer }
                ?.let { statusBar(video, it, look, screen, phone.picture) }
            // The glass of a screen, which a window does not have
            if (look.bezel > 0 && track.glare > 0) glare(screen, phone.pose.yaw, track.glare)
        }
    }
}

private fun DrawScope.rim(body: Rect, radius: Float, inset: Float, color: Long) =
    drawPath(roundRect(body.deflate(inset), radius - inset), Color(color))

/** Light that slides over the glass as the phone turns. */
private fun DrawScope.glare(screen: Rect, yaw: Double, strength: Double) {
    val unit = screen.width
    val x = screen.left + unit * (0.5f + (yaw / 26).toFloat())
    val light = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = 0f),
            Color.White.copy(alpha = 0.13f * strength.coerceAtMost(1.0).toFloat()),
            Color.White.copy(alpha = 0f),
        ),
        Offset(x - 0.3f * unit, screen.top + 0.38f * screen.height),
        Offset(x + 0.3f * unit, screen.top + 0.62f * screen.height),
    )
    drawRect(light, screen.topLeft, screen.size)
}
