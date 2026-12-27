package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.cli.VideoFolder.Companion.inside
import dev.ribod.storestudio.video.engine.FrameRenderer
import dev.ribod.storestudio.video.engine.textProblems
import dev.ribod.storestudio.video.model.Problem
import dev.ribod.storestudio.video.model.VideoProject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val VIDEO = Param("video", "Name of the video, without .video.json", required = true)
private val FORMAT = Param("format", "One of the formats of the video. Its own shape by default")
private val LOCALE = Param("locale", "Language, for example es-419. The first one by default")

/** Everything that can be done with a video, for people, for the editor and for AI agents. */
val OPERATIONS = PROJECT_OPERATIONS + EDIT_OPERATIONS + SUBTITLE_OPERATIONS + listOf(
    Operation("list", "Lists the videos of the project.") { folder, _ ->
        Outcome(folder.ids().joinToString("\n").ifEmpty { "There are no videos in ${folder.root}" })
    },
    Operation(
        "create",
        "Creates an empty video.",
        listOf(
            VIDEO,
            Param("size", "Canvas in pixels, 1080x1920 by default"),
            Param("duration", "Seconds, 15 by default", Kind.NUMBER),
            Param("locales", "Languages separated by commas, en-US by default"),
            Param("font", "Font file inside the folder, for example assets/inter.ttf"),
        ),
    ) { folder, args ->
        val locales = (args.optional("locales") ?: "en-US").split(',').map {
            JsonPrimitive(it.trim())
        }
        val tree = mapOf(
            "schemaVersion" to JsonPrimitive(VideoProject.SCHEMA_VERSION),
            "id" to JsonPrimitive(args.text("video")),
            "size" to JsonPrimitive(args.optional("size") ?: "1080x1920"),
            "duration" to seconds(args.number("duration") ?: 15.0),
            "locales" to JsonArray(locales),
        ) + listOfNotNull(args.optional("font")?.let { "font" to JsonPrimitive(it) }) +
            ("tracks" to JsonArray(emptyList()))
        folder.create(args.text("video"), JsonObject(tree))
        Outcome("Created ${folder.file(args.text("video"))}")
    },
    Operation(
        "duplicate",
        "Copies a video with another name.",
        listOf(VIDEO, Param("to", "Name of the copy", required = true)),
    ) { folder, args ->
        val copy = dev.ribod.storestudio.video.model.VideoJson.parse(
            folder.text(args.text("video")),
        )
        folder.create(args.text("to"), JsonObject(copy + ("id" to JsonPrimitive(args.text("to")))))
        Outcome("Created ${folder.file(args.text("to"))}")
    },
    Operation("show", "Shows the whole video file.", listOf(VIDEO)) { folder, args ->
        Outcome(folder.text(args.text("video")))
    },
    Operation(
        "check",
        "Looks for mistakes: missing files, zones or translations, texts that do not fit. " +
            "It looks at every format unless one is given.",
        listOf(VIDEO, FORMAT, Param("for", "Also what this platform asks for. See platforms")),
    ) { folder, args ->
        val id = args.text("video")
        val target = args.optional("for")?.let(::platform)
        val formats = when {
            args.has("format") -> listOf(args.text("format"))
            target != null -> listOf(target.formatOf(folder, id))
            else -> listOf(null) + folder.formats(id)
        }
        val problems = formats.flatMap { format ->
            val video = folder.open(id, format = format)
            val found = problems(folder, video)
            val asked = if (found.any { it.error }) null else target?.check(folder, video.project)
            (found + asked.orEmpty()).map { it.inside(format) }
        }.distinct()
        val text = problems.joinToString("\n", transform = VideoFolder::line)
        if (problems.any { it.error }) throw VideoException(text)
        Outcome(text.ifEmpty { "Everything is fine" })
    },
    Operation(
        "resources",
        "Finds texts, plurals, colours, pictures and fonts of the app to use in a video, " +
            "for example \"text\": \"@string/title\". With arguments: " +
            "{\"resource\":\"@plurals/days\",\"count\":3}.",
        listOf(
            Param("find", "Part of the name or of the value"),
            Param("type", "Only string, plurals, color, drawable, mipmap or font"),
            Param("locale", "Language of the texts, for example es-419"),
        ),
    ) { folder, args ->
        val found = folder.resources?.search(args.optional("find").orEmpty(), args.optional("type"))
            ?: throw VideoException("There is no app project around ${folder.root}")
        val more = if (found.size > MAX_FOUND) "\n… and ${found.size - MAX_FOUND} more" else ""
        val locale = args.optional("locale")
        val lines = found.take(MAX_FOUND).map { (ref, value) ->
            val shown = if (locale == null || ref.type != "string") {
                value
            } else {
                runCatching { folder.resources.text(ref, locale) }.getOrDefault(value)
            }
            "$ref  ${shown.replace("\n", "\\n")}"
        }
        Outcome(lines.joinToString("\n").ifEmpty { "Nothing was found" } + more)
    },
    Operation(
        "platforms",
        "Lists where a video can go and what each place asks for: shape, length, frames and size.",
    ) { _, _ -> Outcome(PLATFORMS.joinToString("\n")) },
    Operation(
        "benchmark",
        "Exports a few seconds and says how long the whole video takes on this computer, to know " +
            "for example if a CI server can make it.",
        listOf(
            VIDEO,
            Param(
                "seconds",
                "How much to export, in parts of the whole video. 8 by default",
                Kind.NUMBER,
            ),
            LOCALE,
            FORMAT,
            WORKERS,
        ),
        ::benchmark,
    ),
    Operation(
        "clips",
        "Records the clips made from composables, with their marks and the places of the elements.",
        listOf(
            Param("clip", "Only these clips, separated by commas"),
            Param("devices", "Only these devices, separated by commas"),
            Param("locales", "Only these languages, separated by commas"),
            Param("task", "Gradle task. For only one module, :app:storeVideoClips"),
        ),
        ::recordClips,
    ),
    Operation(
        "frame",
        "Draws one instant as a PNG.",
        listOf(VIDEO, Param("at", "Second", Kind.NUMBER, required = true), LOCALE, FORMAT, OUT),
    ) { folder, args ->
        sheet(folder, args, listOf(args.number("at")!!), columns = 1, scale = 0.5)
    },
    Operation(
        "sheet",
        "Draws several instants in one PNG, to look at a whole video or a part of it.",
        listOf(
            VIDEO,
            Param("from", "First second, 0 by default", Kind.NUMBER),
            Param("to", "Last second, the end by default", Kind.NUMBER),
            Param("count", "How many, 12 by default", Kind.NUMBER),
            LOCALE,
            FORMAT,
            OUT,
        ),
    ) { folder, args ->
        val project = folder.load(args.text("video"), args.optional("format"))
        val from = args.number("from") ?: 0.0
        val to = args.number("to") ?: (project.duration - 1.0 / project.fps)
        val count = (args.number("count") ?: 12.0).toInt().coerceIn(1, 60)
        val times = List(count) { from + (to - from) * it / maxOf(1, count - 1) }
        sheet(folder, args, times, columns = minOf(count, 6), scale = 0.25)
    },
    Operation(
        "preview",
        "Opens the video in the browser, with sound. It follows the changes made to the file.",
        listOf(VIDEO, Param("port", "Port of this computer, a free one by default", Kind.NUMBER)),
    ) { folder, args ->
        folder.load(args.text("video"))
        val server = PreviewServer(folder, args.number("port")?.toInt() ?: 0)
        Runtime.getRuntime().addShutdownHook(Thread(server::close))
        Outcome(server.url(args.text("video")), keepsRunning = true)
    },
    Operation(
        "render",
        "Exports the MP4, in every language unless one is given.",
        listOf(
            VIDEO,
            Param("locale", "Only this language"),
            Param("from", "First second of a part", Kind.NUMBER),
            Param("to", "Last second of a part", Kind.NUMBER),
            Param("width", "Smaller width, for a quick look", Kind.NUMBER),
            Param("format", "One of the formats of the video, or all"),
            Param("for", "The platform it is for: it sets frames, rate and size. See platforms"),
            WORKERS,
            Param(
                "layers",
                "yes to also get the video in pieces for another editor: every track with a " +
                    "transparent background and every sound in its own file. They are large",
            ),
            Param("out", "Folder for the files, build/store/videos by default"),
        ),
    ) { folder, args -> Outcome(renderVideo(folder, args, reporter()).joinToString("\n")) },

) + ASSET_OPERATIONS + NOTES_OPERATIONS + PACKING_OPERATIONS

private const val MAX_FOUND = 200

private val WORKERS get() = Param(
    "workers",
    "How many parts are drawn at once. Half of the cores by default, up to 4, or 3 when the " +
        "graphics card draws",
    Kind.NUMBER,
)

private val OUT get() = Param("out", "PNG file to write")

internal fun problems(folder: VideoFolder, video: LoadedVideo): List<Problem> {
    val project = video.project
    val problems = folder.check(video)
    if (problems.any { it.error }) return problems
    // Texts can only be measured once their fonts are there
    return problems + project.locales.flatMap { locale ->
        FileAssets(folder, project).use { assets ->
            FrameRenderer(project, locale, assets, width = 2).use { it.painter.textProblems() }
        }
    }
}

internal fun locale(project: VideoProject, args: Args): String {
    val locale = args.optional("locale") ?: return project.locales.first()
    if (locale !in project.locales) {
        throw VideoException("${project.id} has no \"$locale\". Languages: ${project.locales}")
    }
    return locale
}
