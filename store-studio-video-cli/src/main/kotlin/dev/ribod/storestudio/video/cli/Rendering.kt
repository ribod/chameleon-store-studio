package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.engine.FrameRenderer
import java.io.File

/** How far the export of one file is. [label] says which one. */
internal typealias Progress = (label: String, done: Int, total: Int) -> Unit

/** Exports what the `render` operation was asked for and returns the files. */
internal fun renderVideo(folder: VideoFolder, args: Args, progress: Progress): List<String> {
    val id = args.text("video")
    val platform = args.optional("for")?.let(::platform)
    val formats = when (val asked = args.optional("format")) {
        null -> listOf(platform?.formatOf(folder, id))
        "all" -> listOf(null) + folder.formats(id)
        else -> listOf(asked)
    }
    return formats.flatMap { render(folder, args, it, platform, progress) }
}

/** Tells how it goes every ten percent. The standard output belongs to the answer (and to MCP). */
internal fun reporter(): Progress {
    var last = ""
    return { label, done, total ->
        val percent = done * 100 / total
        val step = "$label ${percent / 10}"
        if (step != last) System.err.println("$label $percent%")
        last = step
    }
}

private fun render(
    folder: VideoFolder,
    args: Args,
    format: String?,
    platform: Platform?,
    progress: Progress,
): List<String> {
    val project = folder.load(args.text("video"), format)
    platform?.check(folder, project)?.filter { it.error }?.takeIf { it.isNotEmpty() }?.let {
        throw VideoException(it.joinToString("\n", transform = VideoFolder::line))
    }
    val locales = if (args.has("locale")) listOf(locale(project, args)) else project.locales
    val target = args.optional("out")?.let(::File) ?: folder.build
    // A part does not take the place of the whole video
    val part = "part".takeIf { args.has("from") || args.has("to") }
    return locales.map { locale ->
        val name = listOfNotNull(project.id, format, platform?.id, locale, part).joinToString("-")
        val out = File(target, "$name.mp4")
        val from = args.number("from") ?: 0.0
        val to = args.number("to") ?: project.duration
        val workers = args.number("workers")?.toInt() ?: Exporter.usualWorkers
        Exporter(folder, project, workers).export(
            locale = locale,
            out = out,
            from = from,
            to = to,
            width = args.number("width")?.toInt()?.coerceIn(2, 4096)
                ?: platform?.widthFor(project) ?: project.width,
            platform = platform,
        ) { done, total ->
            progress(listOfNotNull(locale, format).joinToString(" "), done, total)
        }
        platform?.verify(out)
        val lines = SubtitleFile.lines(project, locale).takeIf { part == null }
        val subtitles = File(target, "$name.srt")
        lines?.let { subtitles.writeText(SubtitleFile.srt(it)) }
        val pieces = if (args.optional("layers") != "yes") {
            emptyList()
        } else {
            val pieces = File(target, "$name-layers")
            layers(folder, project, locale, pieces, workers, from, to, progress)
        }
        listOfNotNull(out.absolutePath, lines?.let { subtitles.absolutePath }) +
            pieces.map { it.absolutePath }
    }.flatten()
}

internal fun sheet(
    folder: VideoFolder,
    args: Args,
    times: List<Double>,
    columns: Int,
    scale: Double,
): Outcome {
    val project = folder.load(args.text("video"), args.optional("format"))
    val locale = locale(project, args)
    val out = args.optional("out")?.let(::File)
        ?: File(
            folder.build,
            "${listOfNotNull(
                project.id,
                project.format,
                locale,
            ).joinToString("-")}-${if (times.size == 1) "frame" else "sheet"}.png",
        )
    FileAssets(folder, project).use { assets ->
        val width = (project.width * scale).toInt() / 2 * 2
        FrameRenderer(project, locale, assets, width).use { renderer ->
            val pictures = times.map { renderer.png(it.coerceIn(0.0, project.duration)) }
            out.absoluteFile.parentFile.mkdirs()
            out.writeBytes(if (pictures.size == 1) pictures[0] else contactSheet(pictures, columns))
        }
    }
    val seconds = times.joinToString(" ") { "%.2f".format(java.util.Locale.ROOT, it) }
    return Outcome("${out.absolutePath}\nSeconds: $seconds", picture = out)
}
