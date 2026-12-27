package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.Size
import dev.ribod.storestudio.video.model.DeviceTrack
import dev.ribod.storestudio.video.model.ZoneRef

/** A named part of the screen of [track]: its four corners as fractions of the canvas. */
public class ZoneOnCanvas(
    public val track: String,
    public val name: String,
    public val corners: List<Pair<Double, Double>>,
)

/** Where the elements of the app are at [seconds], so that an editor can choose them by hand. */
public fun VideoPainter.zonesAt(seconds: Double): List<ZoneOnCanvas> {
    val width = 1000.0
    val height = width * project.height / project.width
    val canvas = Size(width.toFloat(), height.toFloat())
    return project.tracks.filterIsInstance<DeviceTrack>().flatMap { track ->
        val phone = phoneAt(this, track, seconds, canvas) ?: return@flatMap emptyList()
        val screen = phone.screen
        val names = project.clips[phone.item.clip]?.zones?.keys.orEmpty()
        names.mapNotNull { name ->
            val zone = timeline.zone(ZoneRef.Named(name), phone.item, seconds)
            if (zone == null || zone.width <= 0 || zone.height <= 0) return@mapNotNull null
            val right = zone.x + zone.width
            val bottom = zone.y + zone.height
            val corners = listOf(
                zone.x to zone.y,
                right to zone.y,
                right to bottom,
                zone.x to bottom,
            ).map { (x, y) ->
                val (px, py) = phone.pose.project(
                    screen.left + x * screen.width,
                    screen.top + y * screen.height,
                    0.0,
                    VIEWER * width,
                )
                phone.pose.x + px / width to phone.pose.y + py / height
            }
            ZoneOnCanvas(track.id, name, corners)
        }
    }
}
