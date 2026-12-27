package dev.ribod.storestudio.video.model

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** What a [VideoProject] looks like at an instant, for one locale. */
public class Timeline(public val project: VideoProject, public val locale: String) {
    public fun <T> resolve(value: Localized<T>): T = value.resolve(locale, project.locales)

    /** The last item that covers [t], so the one that starts later wins. */
    public fun <I : TimedItem> active(items: List<I>, t: Double): I? =
        items.lastOrNull { t >= it.start - EPSILON && t < it.end - EPSILON }

    /** The second of the clip that is shown at [t]. */
    public fun clipSecond(
        clip: String,
        from: ClipTime,
        start: Double,
        speed: Double,
        t: Double,
    ): Double {
        val origin = when (from) {
            is ClipTime.Second -> from.value
            is ClipTime.Mark -> project.clips[clip]?.marks?.get(from.name)?.let(::resolve) ?: 0.0
        }
        return (origin + (t - start) * speed).coerceAtLeast(0.0)
    }

    /** The place of [ref] at [t] on the screen that shows [item], or null when it has no such zone. */
    public fun zone(ref: ZoneRef, item: ScreenItem?, t: Double): Rect? = when (ref) {
        is ZoneRef.Fixed -> ref.rect

        is ZoneRef.Named -> item?.let {
            project.clips[it.clip]?.zones?.get(ref.name)?.let(::resolve)
                ?.at(clipSecond(it.clip, it.from, it.start, it.speed, t))
        }
    }

    /** What surrounds the screen of [item]: what the track says or the device of the clip. */
    public fun frame(track: DeviceTrack, item: ScreenItem): DeviceFrame =
        listOfNotNull(track.frame, project.clips[item.clip]?.device, project.device)
            .firstOrNull { it != DeviceFrame.AUTO } ?: DeviceFrame.PHONE

    /** The phone a tap or lift track belongs to: the one it names, or the first. */
    public fun device(id: String?): DeviceTrack? =
        project.tracks.filterIsInstance<DeviceTrack>().firstOrNull { id == null || it.id == id }

    /** Where the keys of a [camera] leave things at [t]. [items] tell which clip names the zones. */
    public fun placed(
        camera: List<CameraKey>,
        items: List<ScreenItem>,
        t: Double,
        rest: Pose = Pose(),
    ): Pose {
        var pose = rest
        camera.sortedBy { it.at }.forEachIndexed { i, key ->
            if (i > 0 && t < key.at - EPSILON) return@forEachIndexed
            val length = key.length.coerceAtLeast(EPSILON)
            val p = if (i == 0) 1.0 else key.ease.at((t - key.at) / length)
            val item = active(items, t) ?: active(items, key.at) ?: items.firstOrNull()
            val focus = key.focus?.let { zone(it, item, t) }
            fun go(from: Double, to: Double?) = if (to == null) from else from + (to - from) * p
            pose = Pose(
                size = go(pose.size, key.size),
                x = go(pose.x, key.x),
                y = go(pose.y, key.y),
                yaw = go(pose.yaw, key.yaw),
                pitch = go(pose.pitch, key.pitch),
                roll = go(pose.roll, key.roll),
                focusX = go(pose.focusX, focus?.centerX),
                focusY = go(pose.focusY, focus?.centerY),
            )
        }
        return pose
    }

    public fun pose(track: DeviceTrack, t: Double): Pose {
        // With fit, the device rests in the middle and as large as it may be
        val rest = if (track.fit == null) Pose() else Pose(size = 1.0, y = 0.5)
        val pose = placed(track.camera, track.items, t, rest)
        val s = track.sway
        val pulse = track.beat?.let { exp(-((t * it / 60) % 1.0) * 60 / it * 7 * 2) } ?: 0.0
        return pose.copy(
            size = pose.size * (1 + 0.007 * pulse),
            x = pose.x + s * 0.0065 * sin(t * 0.9),
            y = pose.y + s * 0.0047 * sin(t * 1.25 + 1),
            yaw = pose.yaw + s * 2.6 * sin(t * 0.8),
            pitch = pose.pitch + s * 1.6 * sin(t * 1.05 + 2),
            roll = pose.roll + s * 0.5 * sin(t * 0.7),
        )
    }

    private companion object {
        const val EPSILON = 1e-6
    }
}

/** Placement of the phone. [size], [x] and [y] are fractions of the canvas, angles are degrees. */
public data class Pose(
    val size: Double = 0.65,
    val x: Double = 0.5,
    val y: Double = 0.6,
    val yaw: Double = 0.0,
    val pitch: Double = 0.0,
    val roll: Double = 0.0,
    val focusX: Double = 0.5,
    val focusY: Double = 0.5,
) {
    /**
     * Projects a point given from the focused place, in canvas pixels and with [z] towards the
     * viewer. The result is also relative to that place.
     */
    public fun project(px: Double, py: Double, z: Double, distance: Double): Pair<Double, Double> {
        val r = PI / 180
        val x1 = px * cos(roll * r) - py * sin(roll * r)
        val y1 = px * sin(roll * r) + py * cos(roll * r)
        val x2 = x1 * cos(yaw * r) + z * sin(yaw * r)
        val z2 = -x1 * sin(yaw * r) + z * cos(yaw * r)
        val y2 = y1 * cos(pitch * r) - z2 * sin(pitch * r)
        val z3 = y1 * sin(pitch * r) + z2 * cos(pitch * r)
        val k = distance / (distance - z3)
        return x2 * k to y2 * k
    }
}
