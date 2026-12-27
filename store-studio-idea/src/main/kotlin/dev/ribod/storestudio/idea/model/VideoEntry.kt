package dev.ribod.storestudio.idea.model

import java.io.File

/** One `<module>/videos/<name>.video.json`. With a [problem], only the file and the module count. */
public data class VideoEntry(
    val moduleName: String,
    val moduleDir: File,
    val jsonFile: File,
    /** The file name without `.video.json`: what `--video=` takes. */
    val name: String,
    val size: String = "",
    val duration: Double = 0.0,
    val locales: List<String> = emptyList(),
    val formats: List<String> = emptyList(),
    val files: List<VideoFile> = emptyList(),
    val problem: String? = null,
)

/** One MP4 the video exports to; a null [format] is the shape the video is written in. */
public data class VideoFile(
    val locale: String,
    val format: String?,
    val file: File,
    val state: VideoState,
)

public enum class VideoState(public val text: String) {
    NOT_EXPORTED("Not exported"),
    EXPORTED("Exported"),
    OUT_OF_DATE("Out of date"),
}
