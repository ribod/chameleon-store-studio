package dev.ribod.storestudio.video.cli

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val VIDEO = Param("video", "Name of the video, without .video.json", required = true)
private val ID = Param("id", "Id of the element or track", required = true)

/** Changes to the elements of a video. */
internal val EDIT_OPERATIONS: List<Operation> = listOf(
    Operation(
        "add-track",
        "Adds a track in front of the others.",
        listOf(
            VIDEO,
            ID,
            Param(
                "type",
                "media, device, lift, tap, text, shape, effect, subtitles, notes or audio",
                required = true,
            ),
            Param("values", "Other fields of the track, as JSON", Kind.OBJECT),
            Param("position", "0 puts it at the back", Kind.NUMBER),
        ),
    ) { folder, args ->
        val track = JsonObject(
            mapOf(
                "id" to JsonPrimitive(args.text("id")),
                "type" to JsonPrimitive(args.text("type")),
                "items" to JsonArray(emptyList()),
            ) + if (args.has("values")) args.objectOf("values") else emptyMap(),
        )
        folder.edit(args.text("video")) { tree ->
            val tracks = (tree["tracks"] as? JsonArray).orEmpty().toMutableList()
            tracks.add(
                (args.number("position")?.toInt() ?: tracks.size).coerceIn(0, tracks.size),
                track,
            )
            JsonObject(tree + ("tracks" to JsonArray(tracks)))
        }
        Outcome("Added the track ${args.text("id")}")
    },
    Operation(
        "add",
        "Adds an element to a track, for example {\"start\":2,\"end\":4,\"text\":\"Hi\"}.",
        listOf(
            VIDEO,
            Param("track", "Id of the track", required = true),
            Param("item", "The element, as JSON", Kind.OBJECT, required = true),
            Param("list", "items, or camera for the movements of a phone. items by default"),
        ),
    ) { folder, args ->
        val list = args.optional("list") ?: "items"
        if (list != "items" && list != "camera") throw VideoException("--list is items or camera")
        folder.edit(args.text("video")) {
            it.adding(args.text("track"), list, args.objectOf("item"))
        }
        Outcome("Added to ${args.text("track")}")
    },
    Operation(
        "set",
        "Changes fields of an element or track. null takes a field away.",
        listOf(
            VIDEO,
            ID,
            Param("values", "The fields, as JSON", Kind.OBJECT, required = true),
            ONLY_FORMAT,
        ),
    ) { folder, args ->
        val values = args.objectOf("values")
        folder.edit(args.text("video")) { tree ->
            args.optional("format")?.let { tree.changingInFormat(it, args.text("id"), values) }
                ?: tree.changing(args.text("id")) { it.merged(values) }
        }
        Outcome("Changed ${args.text("id")}")
    },
    Operation(
        "reset",
        "Forgets what a format changes in an element, or brings back one it had removed.",
        listOf(VIDEO, ID, Param("format", "The format", required = true)),
    ) { folder, args ->
        folder.edit(args.text("video")) { tree ->
            tree.changingFormat(args.text("format")) { format ->
                val changes = (format["changes"] as? JsonObject).orEmpty() - args.text("id")
                JsonObject(
                    if (changes.isEmpty()) {
                        format - "changes"
                    } else {
                        format +
                            ("changes" to JsonObject(changes))
                    },
                )
            }
        }
        Outcome("${args.text("id")} is the same again in ${args.text("format")}")
    },
    Operation(
        "format",
        "Makes the same video in another shape, for example wide for YouTube, or changes that " +
            "shape. Then use set and remove with --format for what is different there.",
        listOf(
            VIDEO,
            Param("name", "Name of the format, for example wide", required = true),
            Param("size", "Canvas in pixels, for example 1920x1080"),
            Param("duration", "Seconds, when it lasts something else", Kind.NUMBER),
            Param("fps", "Frames per second, when they are others", Kind.NUMBER),
            Param("device", "The device it shows, for clips with {device} in their name"),
            Param("remove", "yes takes the format away"),
        ),
    ) { folder, args ->
        val name = args.text("name")
        if (!Regex("[A-Za-z0-9_-]+").matches(name)) {
            throw VideoException("\"$name\" is not a name: use letters, numbers, - and _")
        }
        val removed = args.optional("remove") == "yes"
        val values = listOfNotNull(
            args.optional("size")?.let { "size" to JsonPrimitive(it) },
            args.number("duration")?.let { "duration" to seconds(it) },
            args.number("fps")?.let { "fps" to JsonPrimitive(it.toInt()) },
            args.optional("device")?.let { "device" to JsonPrimitive(it) },
        )
        folder.edit(args.text("video")) { tree ->
            tree.changingFormat(name) { if (removed) null else JsonObject(it + values) }
        }
        Outcome(if (removed) "Removed the format $name" else "The format $name is ready")
    },
    Operation(
        "set-video",
        "Changes the video itself: duration, fps, size, locales, font.",
        listOf(VIDEO, Param("values", "The fields, as JSON", Kind.OBJECT, required = true)),
    ) { folder, args ->
        val values = args.objectOf("values")
        if ("id" in values) throw VideoException("The id is the name of the file; use duplicate")
        folder.edit(args.text("video")) { it.merged(values) }
        Outcome("Changed ${args.text("video")}")
    },
    Operation(
        "move",
        "Moves an element to another second and keeps its length.",
        listOf(VIDEO, ID, Param("start", "New second", Kind.NUMBER, required = true)),
    ) { folder, args ->
        folder.edit(args.text("video")) { it.movingTo(args.text("id"), args.number("start")!!) }
        Outcome("Moved ${args.text("id")}")
    },
    Operation(
        "remove",
        "Takes an element or a whole track away.",
        listOf(VIDEO, ID, ONLY_FORMAT),
    ) { folder, args ->
        folder.edit(args.text("video")) { tree ->
            args.optional("format")?.let { tree.changingInFormat(it, args.text("id"), null) }
                ?: tree.changing(args.text("id")) { null }
        }
        Outcome("Removed ${args.text("id")}")
    },
    Operation(
        "import",
        "Copies a recording, picture, font or sound into assets/. With --clip it is ready to use as a clip.",
        listOf(
            VIDEO,
            Param("file", "The file to copy", required = true),
            Param("clip", "Name of the clip, for recordings"),
            Param("locale", "Only for this language"),
        ),
        ::import,
    ),
    Operation(
        "mark",
        "Names a second of a clip, so elements can start from it.",
        clipParams() + Param("second", "Second of the clip", Kind.NUMBER, required = true),
    ) { folder, args ->
        nameInClip(folder, args, "marks", seconds(args.number("second")!!))
    },
    Operation(
        "zone",
        "Names a part of the screen of a clip, to focus, lift or tap it.",
        clipParams() + listOf("x", "y", "width", "height").map {
            Param(it, "Fraction of the screen, 0 to 1", Kind.NUMBER, required = true)
        },
    ) { folder, args ->
        val rect = listOf("x", "y", "width", "height").map { JsonPrimitive(args.number(it)!!) }
        nameInClip(folder, args, "zones", JsonArray(rect))
    },
)

private val ONLY_FORMAT get() = Param("format", "Only in this format of the video")

private fun clipParams() = listOf(
    VIDEO,
    Param("clip", "Name of the clip", required = true),
    Param("name", "Name to give", required = true),
    Param("locale", "Only for this language"),
)
