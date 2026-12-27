package dev.ribod.storestudio.video.model

import kotlin.math.roundToInt

/** Something to fix ([error]) or to know about. [where] is the id of the element. */
public data class Problem(val error: Boolean, val where: String, val message: String)

/** Everything that can be known from the file alone, without opening clips or fonts. */
public fun VideoProject.check(): List<Problem> = Checker(this).run()

internal class Checker(private val video: VideoProject) {
    private val problems = mutableListOf<Problem>()

    fun error(where: String, message: String) {
        problems += Problem(true, where, message)
    }

    internal fun warn(where: String, message: String) {
        problems += Problem(false, where, message)
    }

    fun run(): List<Problem> {
        header()
        video.clips.forEach { (id, clip) ->
            translated(id, "src", clip.src)
            clip.zones.forEach { (name, zone) ->
                (listOfNotNull(zone.shared) + zone.byLocale.values).forEach {
                    if (it.keys.isEmpty()) error(name, "the zone is empty")
                    it.keys.forEach { key -> rect(name, key.rect) }
                }
            }
        }
        val ids = video.tracks.flatMap { track ->
            val keys = when (track) {
                is DeviceTrack -> track.camera
                is ShapeTrack -> track.camera
                else -> emptyList()
            }.map { it.id }
            listOf(track.id) + track.items.map { it.id } + keys
        }
        ids.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
            .forEach { error(it, "the id is used more than once") }
        video.tracks.forEach(::track)
        return problems
    }

    private fun header() {
        val where = video.id.ifBlank { "video" }
        if (!Regex("[A-Za-z0-9_-]+").matches(video.id)) {
            error(where, "the id can only have letters, numbers, - and _")
        }
        when {
            video.width <= 0 || video.height <= 0 -> error(where, "size must look like 1080x1920")
            video.width % 2 != 0 || video.height % 2 != 0 -> error(where, "size must be even")
            video.width > 4096 || video.height > 4096 -> error(where, "size is larger than 4096")
        }
        if (video.fps !in 1..120) error(where, "fps must be between 1 and 120")
        if (!(video.duration > 0 && video.duration <= 600)) {
            error(where, "duration must be between 0 and 600 seconds")
        }
        if (video.locales.isEmpty()) error(where, "locales is empty")
    }

    private fun track(track: Track) {
        track.items.forEach { item ->
            if (item.end <= item.start) error(item.id, "it ends before it starts")
            if (item.start < 0) error(item.id, "it starts before the video")
            if (item.end > video.duration + 1e-6) error(item.id, "it ends after the video")
        }
        when (track) {
            is MediaTrack -> track.items.forEach(::media)

            is DeviceTrack -> device(track)

            is LiftTrack -> track.items.forEach { zone(it, it.zone, track.device) }

            is TapTrack -> track.items.forEach {
                zone(it, it.zone, track.device)
                color(it.id, it.color)
            }

            is TextTrack -> track.items.forEach(::text)

            is ShapeTrack -> shapes(track)

            is EffectTrack -> track.items.forEach { item ->
                if (item.colors.isEmpty()) error(item.id, "colors is empty")
                item.colors.forEach { color(item.id, it) }
            }

            is AudioTrack -> track.items.forEach { translated(it.id, "src", it.src) }

            is SubtitleTrack -> subtitles(track)

            is NotesTrack -> notes(track)
        }
    }

    private fun subtitles(track: SubtitleTrack) {
        listOfNotNull(track.color, track.background).forEach { color(track.id, it) }
        if (track.burn && track.font == null && video.font == null) {
            error(track.id, "there is no font to write it")
        }
        if (track.size <= 0) error(track.id, "size must be more than 0")
        track.items.forEach { translated(it.id, "text", it.text) }
        track.items.sortedBy { it.start }.zipWithNext { one, next ->
            if (one.end >
                next.start + 1e-6
            ) {
                warn(one.id, "it is still there when ${next.id} begins")
            }
        }
    }

    private fun media(item: MediaItem) {
        // The colours of a shader are only what it receives
        val colors = item.colors.takeIf { item.shader == null }
        val sources = listOfNotNull(item.color, colors, item.image, item.clip, item.shader)
        if (sources.size != 1) {
            error(item.id, "needs one of color, colors, image, clip or shader")
        }
        item.color?.let { color(item.id, it) }
        item.colors?.forEach { color(item.id, it) }
        if (item.shader == null && item.colors != null &&
            item.colors.size < 2
        ) {
            error(item.id, "colors needs two or more")
        }
        if (item.motion != MediaMotion.STILL && item.colors == null) {
            error(item.id, "motion needs colors")
        }
        item.image?.let { translated(item.id, "image", it) }
        item.clip?.let { clip(item.id, it, item.from, item.speed) }
    }

    private fun shapes(track: ShapeTrack) {
        if (track.viewport.size != 2 || track.viewport.any { it <= 0 }) {
            error(track.id, "viewport must be [width, height]")
        }
        track.camera.forEach { key ->
            if (key.at < 0 || key.at > video.duration) error(key.id, "it is outside the video")
            if (key.focus is ZoneRef.Named) error(key.id, "shapes have no named zones")
        }
        track.items.forEach {
            color(it.id, it.color)
            if (it.pivot != null && it.pivot.size != 2) error(it.id, "pivot must be [x, y]")
        }
    }

    private fun device(track: DeviceTrack) {
        track.items.forEach { clip(it.id, it.clip, it.from, it.speed) }
        track.statusBar?.let { statusBar(track.id, it) }
        if (track.statusBar != null && track.frame in COMPUTERS) {
            warn(track.id, "this device has no status bar; it is not drawn")
        }
        if (track.fit != null && track.fit !in 0.05..1.5) error(track.id, "fit must be from 0 to 1")
        track.items.sortedBy { it.start }.zipWithNext(::jumpsBack)
        track.camera.forEach { key ->
            if (key.at < 0 || key.at > video.duration) error(key.id, "it is outside the video")
            val focus = key.focus
            val item = Timeline(video, "").active(track.items, key.at)
            if (focus is ZoneRef.Named && !hasZone(item?.clip, focus.name)) {
                error(key.id, "the clip on screen has no zone \"${focus.name}\"")
            }
        }
    }

    /** Playing past the start of the next part shows it for an instant before it begins. */
    private fun jumpsBack(item: ScreenItem, next: ScreenItem) {
        if (item.clip != next.clip) return
        val over = video.locales.maxOfOrNull { locale ->
            val timeline = Timeline(video, locale)
            fun ScreenItem.second(t: Double) = timeline.clipSecond(clip, from, start, speed, t)
            val begins = next.second(next.start)
            if (item.second(item.start) >= begins) return@maxOfOrNull 0.0
            item.second(minOf(item.end, next.start)) - begins
        } ?: 0.0
        if (over > 1.5 / video.fps) {
            val time = (over * 100).roundToInt() / 100.0
            warn(item.id, "it plays $time s of \"${next.id}\" and then the screen jumps back")
        }
    }

    private fun statusBar(where: String, bar: StatusBar) {
        val levels = listOf("wifi" to bar.wifi, "cellular" to bar.cellular)
        levels.filter { it.second != null && it.second !in 0..4 }
            .forEach { error(where, "${it.first} must be between 0 and 4") }
        if (bar.battery != null && bar.battery !in 0..100) {
            error(where, "battery must be between 0 and 100")
        }
    }

    private fun clip(where: String, clip: String, from: ClipTime, speed: Double) {
        if (speed <= 0) error(where, "speed must be more than 0")
        val known = video.clips[clip] ?: return error(where, "there is no clip \"$clip\"")
        if (from is ClipTime.Mark && from.name !in known.marks) {
            error(where, "the clip \"$clip\" has no mark \"${from.name}\"")
        }
    }

    private fun zone(item: TimedItem, ref: ZoneRef, device: String?) {
        val timeline = Timeline(video, "")
        val track =
            timeline.device(device) ?: return error(item.id, "there is no phone to use it on")
        when (ref) {
            is ZoneRef.Fixed -> rect(item.id, ref.rect)

            is ZoneRef.Named -> {
                val clip = timeline.active(track.items, item.start)?.clip
                if (!hasZone(clip, ref.name)) {
                    error(item.id, "the clip on screen has no zone \"${ref.name}\"")
                }
            }
        }
    }

    private fun hasZone(clip: String?, name: String) =
        video.clips[clip]?.zones?.containsKey(name) == true

    private fun rect(where: String, rect: Rect) {
        if (rect.width <= 0 || rect.height <= 0) error(where, "the zone is empty")
    }

    private fun text(item: TextItem) {
        translated(item.id, "text", item.text)
        (listOfNotNull(item.color, item.highlight) + item.colors.orEmpty())
            .forEach { color(item.id, it) }
        if (item.font == null && video.font == null) error(item.id, "there is no font to write it")
        if (item.size <= 0) error(item.id, "size must be more than 0")
    }

    private fun color(where: String, value: String) {
        if (parseColor(value) == null) error(where, "\"$value\" is not a colour like #RRGGBB")
    }

    private fun translated(where: String, field: String, value: Localized<*>) {
        video.locales.filter(value::isMissing).forEach {
            warn(where, "$field has no value for $it; another language is used")
        }
    }
}

/** `#RRGGBB` or `#AARRGGBB` as ARGB, or null. */
public fun parseColor(text: String): Long? {
    val hex = text.removePrefix("#")
    if (!text.startsWith("#") || (hex.length != 6 && hex.length != 8)) return null
    val value = hex.toLongOrNull(16) ?: return null
    return if (hex.length == 6) value or 0xFF000000 else value
}

private val COMPUTERS = setOf(
    DeviceFrame.LAPTOP,
    DeviceFrame.WINDOW,
    DeviceFrame.BROWSER,
    DeviceFrame.TV,
    DeviceFrame.WATCH,
    DeviceFrame.WATCH_SQUARE,
    DeviceFrame.CAR,
    DeviceFrame.XR,
)
