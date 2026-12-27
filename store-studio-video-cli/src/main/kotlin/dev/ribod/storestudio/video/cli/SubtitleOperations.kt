package dev.ribod.storestudio.video.cli

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File

private val VIDEO = Param("video", "Name of the video, without .video.json", required = true)

internal val SUBTITLE_OPERATIONS: List<Operation> = listOf(
    Operation(
        "import-subtitles",
        "Adds the subtitles of a .srt or .vtt file. Another language goes next to the one that " +
            "is there, line by line.",
        listOf(
            VIDEO,
            Param("file", "The .srt or .vtt file", required = true),
            Param("locale", "Its language. The first one of the video by default"),
            Param("track", "Id of the subtitles track, subtitles by default"),
        ),
        ::importSubtitles,
    ),
    Operation(
        "export-subtitles",
        "Writes the subtitles of every language as files.",
        listOf(
            VIDEO,
            Param("format", "One of the formats of the video. Its own shape by default"),
            Param("type", "srt or vtt, srt by default"),
            Param("out", "Folder for the files, build/store/videos by default"),
        ),
    ) { folder, args ->
        val project = folder.load(args.text("video"), args.optional("format"))
        val type = args.optional("type") ?: "srt"
        if (type != "srt" && type != "vtt") throw VideoException("--type is srt or vtt")
        val target = (args.optional("out")?.let(::File) ?: folder.build).apply { mkdirs() }
        val files = project.locales.map { locale ->
            val lines = SubtitleFile.lines(project, locale)
                ?: throw VideoException("${project.id} has no subtitles track")
            val name = listOfNotNull(project.id, project.format, locale).joinToString("-")
            File(target, "$name.$type").apply {
                writeText(if (type == "srt") SubtitleFile.srt(lines) else SubtitleFile.vtt(lines))
            }
        }
        Outcome(files.joinToString("\n") { it.absolutePath })
    },
)

private fun importSubtitles(folder: VideoFolder, args: Args): Outcome {
    val file = File(args.text("file"))
    if (!file.isFile) throw VideoException("There is no file $file")
    val lines = SubtitleFile.read(file.readText())
    val id = args.text("video")
    val project = folder.load(id)
    val locale = args.optional("locale") ?: project.locales.first()
    if (locale !in project.locales) {
        throw VideoException("$id has no \"$locale\". Languages: ${project.locales}")
    }
    val track = args.optional("track") ?: "subtitles"
    folder.edit(id) { tree ->
        val tracks = (tree["tracks"] as? JsonArray).orEmpty()
        val known = tracks.firstOrNull { it.idOrNull() == track } as? JsonObject
        val old = (known?.get("items") as? JsonArray).orEmpty()
        if (old.isNotEmpty() && old.size != lines.size) {
            throw VideoException(
                "The track has ${old.size} subtitles and the file ${lines.size}. " +
                    "Another language needs the same ones, or its own track with --track",
            )
        }
        val items = lines.mapIndexed { i, line ->
            val before = old.getOrNull(i) as? JsonObject
            val texts = when (val text = before?.get("text")) {
                is JsonObject -> text

                is JsonPrimitive ->
                    JsonObject((project.locales - locale).associateWith { text })

                else -> JsonObject(emptyMap())
            }
            val text = JsonObject(texts + (locale to JsonPrimitive(line.text)))
            JsonObject(
                (before ?: line.placed("$track-${i + 1}", project.duration)) + ("text" to text),
            )
        }
        // Without a font there is nothing to draw them with, but the files still have them
        val new = listOfNotNull(
            "id" to JsonPrimitive(track),
            "type" to JsonPrimitive("subtitles"),
            ("burn" to JsonPrimitive(false)).takeIf { project.font == null },
        ).toMap()
        val next = JsonObject(
            (known ?: new) +
                ("items" to JsonArray(items)),
        )
        val others = tracks.map { if (it === known) next else it }
        JsonObject(tree + ("tracks" to JsonArray(if (known == null) others + next else others)))
    }
    return Outcome("Added ${lines.size} subtitles in $locale to $track")
}

private fun SubtitleFile.Line.placed(id: String, last: Double) = JsonObject(
    mapOf(
        "id" to JsonPrimitive(id),
        "start" to seconds(start.coerceAtMost(last)),
        "end" to seconds(end.coerceAtMost(last)),
    ),
)
