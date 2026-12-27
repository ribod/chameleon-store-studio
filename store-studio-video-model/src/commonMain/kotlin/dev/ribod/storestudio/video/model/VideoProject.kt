package dev.ribod.storestudio.video.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** One video, exactly as its `*.video.json` file describes it. Times are seconds. */
@Serializable
public data class VideoProject(
    val schemaVersion: Int,
    val id: String,
    val size: String,
    val fps: Int = 60,
    val duration: Double,
    /** The first one is the default, used when a text or file has no value for a locale. */
    val locales: List<String>,
    /** Font file for texts that do not choose their own. */
    val font: Localized<String>? = null,
    /**
     * The device this video is for. A `{device}` in the name of a file takes it, and a format can
     * have another one: that is how one file shows the app on every device.
     */
    val device: DeviceFrame? = null,
    val clips: Map<String, Clip> = emptyMap(),
    val tracks: List<Track> = emptyList(),
    /** The same video in other shapes. See [VideoFormat]. */
    val formats: Map<String, VideoFormat> = emptyMap(),
    /** The format this was read in. It is not part of the file. */
    @Transient val format: String? = null,
) {
    val width: Int get() = dimensions().first
    val height: Int get() = dimensions().second
    val frameCount: Int get() = kotlin.math.round(duration * fps).toInt()

    private fun dimensions(): Pair<Int, Int> {
        val parts = size.split('x').mapNotNull(String::toIntOrNull)
        return if (parts.size == 2) parts[0] to parts[1] else 0 to 0
    }

    public companion object {
        public const val SCHEMA_VERSION: Int = 1
    }
}

/**
 * A recording, or another `*.video.json` of the same folder, which is drawn again and not copied:
 * an ending written once can close many videos. [marks] name seconds of it, [zones] name parts of the
 * screen. A clip recorded from composables brings both in the `.clip.json` file next to it.
 */
@Serializable
public data class Clip(
    val src: Localized<String>,
    val marks: Map<String, Localized<Double>> = emptyMap(),
    val zones: Map<String, Localized<Zone>> = emptyMap(),
    /** The device it was recorded on. A clip made from composables says it on its own. */
    val device: DeviceFrame? = null,
)
