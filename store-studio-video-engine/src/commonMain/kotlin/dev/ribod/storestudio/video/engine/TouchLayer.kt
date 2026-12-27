package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import dev.ribod.storestudio.video.model.LiftItem
import dev.ribod.storestudio.video.model.LiftTrack
import dev.ribod.storestudio.video.model.TapItem
import dev.ribod.storestudio.video.model.TapStyle
import dev.ribod.storestudio.video.model.TapTrack
import dev.ribod.storestudio.video.model.TimedItem
import dev.ribod.storestudio.video.model.ZoneRef
import dev.ribod.storestudio.video.model.easeOut
import dev.ribod.storestudio.video.model.overshoot
import dev.ribod.storestudio.video.model.smoothstep
import kotlin.math.max
import kotlin.math.min
import dev.ribod.storestudio.video.model.Rect as Zone

/** Seconds from the moment a finger presses to the end of its item. */
private const val PRESS = 0.4

private const val PHONE_ASPECT = 1.7f

internal fun DrawScope.lifts(video: VideoPainter, track: LiftTrack, t: Double) =
    track.items.forEach { item ->
        touching(video, track.device, item, item.zone, t) { phone, zone ->
            lift(video, phone, zone, item, t)
        }
    }

internal fun DrawScope.taps(video: VideoPainter, track: TapTrack, t: Double) =
    track.items.forEach { item ->
        // The mark of a finger stays where it pressed, even if the app moves or closes the element
        val press = item.end - PRESS - 1.0 / video.project.fps
        val seen = if (item.style == TapStyle.FINGER) min(t, max(press, item.start)) else t
        touching(video, track.device, item, item.zone, t, seen) { phone, zone ->
            onPhone(phone.pose, 0.002 * phone.screen.width) {
                when (item.style) {
                    TapStyle.HALO -> halo(phone.screen, zone, item, t)
                    TapStyle.FINGER -> finger(phone.screen, zone, item, t)
                }
            }
        }
    }

private fun DrawScope.touching(
    video: VideoPainter,
    device: String?,
    item: TimedItem,
    ref: ZoneRef,
    t: Double,
    seen: Double = t,
    draw: DrawScope.(Phone, Zone) -> Unit,
) {
    if (t < item.start || t >= item.end) return
    val track = video.timeline.device(device) ?: return
    val phone = phoneAt(video, track, t, size) ?: return
    val shown = video.timeline.active(track.items, seen) ?: phone.item
    draw(phone, video.timeline.zone(ref, shown, seen) ?: return)
}

/** A piece of the screen that rises and comes back. In a phone it also moves to the middle. */
private fun DrawScope.lift(
    video: VideoPainter,
    phone: Phone,
    zone: Zone,
    item: LiftItem,
    t: Double,
) {
    val picture = phone.picture ?: return
    val screen = phone.screen
    val up = min(overshoot((t - item.start) / 0.42, 1.6), smoothstep((item.end - t) / 0.2))
    val scale = 1 + (item.scale - 1) * up
    // A wide screen has panes, and in the middle the piece would cover another one
    val middle = if (screen.height > PHONE_ASPECT * screen.width) 0.5 else zone.centerX
    val x = zone.centerX + (middle - zone.centerX) * up - zone.width * scale / 2
    val y = zone.centerY + item.dy * up - zone.height * scale / 2
    val target = Rect(
        Offset(
            screen.left + (x * screen.width).toFloat(),
            screen.top + (y * screen.height).toFloat(),
        ),
        Size(
            (zone.width * scale * screen.width).toFloat(),
            (zone.height * scale * screen.height).toFloat(),
        ),
    )
    val unit = screen.width
    val radius = min((item.radius * scale * unit).toFloat(), target.height / 2)
    onPhone(phone.pose, (0.005 + 0.13 * up) * unit) {
        val height = up.toFloat().coerceAtLeast(0f)
        with(video.shadows) {
            shadow(target, radius, 0.07f * unit, 0.04f * unit * height, 0.45f * height)
        }
        clipPath(roundRect(target, radius)) {
            val part = Rect(
                Offset(zone.x.toFloat(), zone.y.toFloat()),
                Size(zone.width.toFloat(), zone.height.toFloat()),
            )
            image(picture, target, part)
        }
    }
}

/** A ring with the shape of the element and a pulse that grows from it, once every 1.2 s. */
private fun DrawScope.halo(screen: Rect, zone: Zone, item: TapItem, t: Double) {
    val unit = screen.width / 411 // one dp of a typical phone
    val ring = zone.on(screen)
    val radius = item.radius?.let { (it * screen.width).toFloat() } ?: (ring.height / 2)
    val color = color(item.color)
    val shown = smoothstep((t - item.start) / 0.2) * smoothstep((item.end - t) / 0.15)
    val pulse = ((t - item.start) % 1.2 / 1.2).toFloat()
    fun outline(grow: Float, color: Color, width: Float, alpha: Float) = drawRoundRect(
        color = color,
        topLeft = Offset(ring.left - grow, ring.top - grow),
        size = Size(ring.width + 2 * grow, ring.height + 2 * grow),
        cornerRadius = CornerRadius(radius + grow),
        alpha = alpha.coerceIn(0f, 1f) * shown.toFloat(),
        style = Stroke(width),
    )
    val rim = if (color.luminance() > 0.5f) Color.Black else Color.White
    outline(0f, rim, 6 * unit, 0.85f)
    outline(0f, color, 3 * unit, 1f)
    outline(10 * unit * easeOut(pulse.toDouble()).toFloat(), color, 3 * unit, 0.6f * (1 - pulse))
}

/** A fingertip that arrives, presses 0.4 s before the end and leaves a wave. */
private fun DrawScope.finger(screen: Rect, zone: Zone, item: TapItem, t: Double) {
    val unit = screen.width / 864
    val center = zone.on(screen).center
    val d = t - (item.end - PRESS)
    val shown = if (d < 0) easeOut((t - item.start) / 0.2) else 1 - easeOut(d / 0.35)
    val press = smoothstep((d + 0.1) / 0.1).toFloat()
    drawCircle(Color(0xFF191C1F), (46 - 10 * press) * unit, center, (0.3 * shown).toFloat())
    drawCircle(Color.White, (38 - 8 * press) * unit, center, (0.75 * shown).toFloat())
    if (d > 0) {
        drawCircle(
            color = color(item.color),
            radius = (36 + 120 * easeOut(d / 0.4)).toFloat() * unit,
            center = center,
            alpha = (0.8 * (1 - d / 0.4)).toFloat().coerceIn(0f, 1f),
            style = Stroke(9 * unit),
        )
    }
}

private fun Zone.on(screen: Rect) = Rect(
    Offset(
        screen.left + (x * screen.width).toFloat(),
        screen.top + (y * screen.height).toFloat(),
    ),
    Size((width * screen.width).toFloat(), (height * screen.height).toFloat()),
)
