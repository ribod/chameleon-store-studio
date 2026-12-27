package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.engine.FrameRenderer
import dev.ribod.storestudio.video.model.VideoJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** What the files of a videos folder are, by the end of their name. */
internal enum class AssetType(vararg val endings: String) {
    CLIP("mov", "mp4", "m4v", "webm", "mkv"),
    IMAGE("png", "jpg", "jpeg", "webp"),
    SOUND("mp3", "m4a", "wav", "aac", "ogg", "flac"),
    FONT("ttf", "otf"),
    ;

    val label get() = name.lowercase()

    companion object {
        fun of(name: String) = entries.firstOrNull { type ->
            name.substringAfterLast('.', "").lowercase() in type.endings
        }
    }
}

internal val ASSET_OPERATIONS = listOf(
    Operation(
        "assets",
        "Lists the videos of the folder and the files they can use: clips, images, sounds and " +
            "fonts, with their size and length.",
        listOf(Param("type", "Only video, clip, image, sound or font")),
    ) { folder, args ->
        val type = args.optional("type")
        if (type != null && type != "video" && AssetType.entries.none { it.label == type }) {
            throw VideoException("--type is video, clip, image, sound or font")
        }
        val videos = if (type == null || type == "video") {
            folder.ids().map { listOf("video", it + VideoFolder.SUFFIX) + about(folder, it) }
        } else {
            emptyList()
        }
        val files = folder.root.walkTopDown().filter { it.isFile }.mapNotNull { file ->
            val found = AssetType.of(file.name)?.takeIf { type == null || it.label == type }
                ?: return@mapNotNull null
            val path = file.relativeTo(folder.root).invariantSeparatorsPath
            listOf(found.label, path) + about(file, found)
        }.sortedWith(compareBy({ it[0] }, { it[1] }))
        Outcome((videos + files).joinToString("\n") { it.joinToString("  ") }.ifEmpty { "Nothing" })
    },
    Operation(
        "thumbnail",
        "Draws a small PNG of a video, a clip or an image, or the shape of the wave of a sound.",
        listOf(
            Param(
                "file",
                "As assets says it, or a picture of the app: @drawable/logo",
                required = true,
            ),
            Param("width", "Pixels, 320 by default", Kind.NUMBER),
        ),
    ) { folder, args ->
        val width = (args.number("width") ?: 320.0).toInt().coerceIn(32, 2048) / 2 * 2
        val picture = thumbnail(folder, args.text("file"), width)
        Outcome(picture.absolutePath, picture = picture)
    },
    SAMPLE,
)

private fun about(folder: VideoFolder, id: String): List<String> = try {
    val tree = VideoJson.parse(folder.text(id))
    fun value(name: String) = (tree[name] as? JsonPrimitive)?.contentOrNull
    val locales = (tree["locales"] as? JsonArray).orEmpty()
        .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    listOfNotNull(value("size"), value("duration")?.let { "$it s" }, locales.joinToString(", "))
} catch (_: Exception) {
    listOf("cannot be read")
}

/** Asking ffmpeg takes a while and the files seldom change. */
private val known = ConcurrentHashMap<String, List<String>>()

private fun about(file: File, type: AssetType): List<String> {
    if (type == AssetType.FONT) return emptyList()
    return known.getOrPut("$file ${file.length()} ${file.lastModified()}") {
        try {
            val info = Ffmpeg.probe(file)
            listOfNotNull(
                "${info.width}x${info.height}".takeIf { type != AssetType.SOUND },
                "%.1f s".format(Locale.ROOT, info.duration).takeIf { type != AssetType.IMAGE },
            )
        } catch (_: VideoException) {
            listOf("cannot be read")
        }
    }
}

/** Kept in `build/` until the file changes. */
private fun thumbnail(folder: VideoFolder, name: String, width: Int): File {
    val path = ResourceRef.parse(name)?.let { ref ->
        val app = folder.resources ?: throw VideoException("There is no app project for $name")
        VideoFolder.RESOURCE + app.file(ref, "").relativeTo(app.root).invariantSeparatorsPath
    } ?: name
    val isVideo = VideoFolder.isVideo(path)
    // A vector of the app comes back already drawn
    val source = folder.asset(path)
    if (!source.isFile) throw VideoException("There is no $path")
    val type = AssetType.of(source.name)
    if (!isVideo && (type == null || type == AssetType.FONT)) {
        throw VideoException("$path has no picture")
    }
    val project = if (isVideo) folder.load(path.removeSuffix(VideoFolder.SUFFIX)) else null
    // A video also changes with the files it uses
    val stamps = (project?.let { folder.files(it) }.orEmpty().map { it.second } + path)
        .map { folder.asset(it) }.joinToString { "$it ${it.length()} ${it.lastModified()}" }
    val out = File(folder.build, "thumbnails/${VideoFolder.hash("$project $stamps $width")}.png")
    if (out.isFile) return out
    out.parentFile.mkdirs()
    val part = File.createTempFile("thumbnail", ".png", out.parentFile)
    try {
        if (project != null) {
            FileAssets(folder, project).use { assets ->
                FrameRenderer(project, project.locales.first(), assets, width).use {
                    part.writeBytes(it.png(project.duration * 0.4))
                }
            }
        } else {
            Ffmpeg.run(picture(source, type!!, width) + part.path)
        }
        part.replace(out)
    } finally {
        part.delete()
    }
    return out
}

private fun picture(source: File, type: AssetType, width: Int): List<String> {
    val start = listOf(Ffmpeg.ffmpeg, "-v", "error", "-y")
    val end = listOf("-frames:v", "1")
    return when (type) {
        AssetType.SOUND -> start + listOf(
            "-i",
            source.path,
            "-filter_complex",
            "aformat=channel_layouts=mono,showwavespic=s=${width}x64:colors=white:scale=sqrt",
        ) + end

        else -> {
            val middle = if (type == AssetType.CLIP) Ffmpeg.probe(source).duration * 0.4 else 0.0
            start + listOf("-ss", "$middle", "-i", source.path, "-vf", "scale=$width:-2") + end
        }
    }
}
