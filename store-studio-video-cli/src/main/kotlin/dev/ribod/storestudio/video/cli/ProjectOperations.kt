package dev.ribod.storestudio.video.cli

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val VIDEO = Param("video", "Only this video. All of them by default")

/** The canvas of a new format for each device, close to its shape and with room around it. */
private val SIZES = mapOf(
    "phone" to "1080x1920",
    "iphone" to "1080x1920",
    "tablet-7" to "1200x1600",
    "tablet" to "1920x1200",
    "ipad" to "1200x1600",
    "laptop" to "1920x1080",
    "watch" to "1080x1080",
    "watch-square" to "1080x1080",
    "tv" to "1920x1080",
    "car" to "1920x1080",
    "xr" to "1920x1080",
)

/** What ties the videos to the project they are in. The Gradle tasks use these ones. */
internal val PROJECT_OPERATIONS: List<Operation> = listOf(
    Operation(
        "approve",
        "Writes down how the videos look and what they say, in .store/videos.json for Git.",
        listOf(VIDEO),
    ) { folder, args -> VideoRegistry(folder).approve(args.optional("video")) },
    Operation(
        "verify",
        "Fails when a video does not look or say what was approved.",
        listOf(VIDEO),
    ) { folder, args -> VideoRegistry(folder).verify(args.optional("video")) },
    Operation(
        "sync",
        "Adds to a video the languages and devices of the project that it does not have. Each " +
            "new device is a format with its own clips, for those named with {device}.",
        listOf(
            VIDEO,
            Param("locales", "Languages separated by commas"),
            Param("devices", "Devices separated by commas: ${SIZES.keys.joinToString()}"),
        ),
        ::sync,
    ),
    Operation("ffmpeg", "Says where the ffmpeg that Chameleon uses is.") { _, _ ->
        Outcome(Ffmpeg.ffmpeg)
    },
)

private fun sync(folder: VideoFolder, args: Args): Outcome {
    fun list(name: String) = args.optional(name)?.split(',')?.map(String::trim).orEmpty()
        .filter(String::isNotEmpty)
    val devices = list("devices")
    devices.firstOrNull { it !in SIZES }?.let {
        throw VideoException("There is no device \"$it\": ${SIZES.keys.joinToString()}")
    }
    val videos = args.optional("video")?.let(::listOf) ?: folder.ids()
    return Outcome(
        videos.joinToString("\n") { id ->
            var added = emptyList<String>()
            // The new clips are usually recorded after this
            folder.edit(id, accepts = VideoFolder::isMissingFile) { tree ->
                val known = (tree["locales"] as? JsonArray).orEmpty()
                val locales = (list("locales") - known.map { it.text() }.toSet())
                val new = missing(tree, devices)
                added = locales + new
                val named = JsonObject(
                    tree + ("locales" to JsonArray(known + locales.map(::JsonPrimitive))),
                )
                new.fold(named) { now, device ->
                    now.changingFormat(device) {
                        JsonObject(
                            mapOf(
                                "size" to JsonPrimitive(SIZES.getValue(device)),
                                "device" to JsonPrimitive(device),
                            ),
                        )
                    }
                }
            }
            "$id: " + if (added.isEmpty()) "it has everything" else "added ${added.joinToString()}"
        },
    )
}

/** Only a video with clips for each device can be shown on another one. */
private fun missing(tree: JsonObject, devices: List<String>): List<String> {
    if ("{device}" !in tree["clips"].toString()) return emptyList()
    val formats = (tree["formats"] as? JsonObject).orEmpty()
    val known = formats.values.mapNotNull { (it as? JsonObject)?.get("device")?.text() } +
        formats.keys + (tree["device"]?.text() ?: "phone")
    return devices - known.toSet()
}

private fun kotlinx.serialization.json.JsonElement.text() =
    (this as? JsonPrimitive)?.content.orEmpty()
