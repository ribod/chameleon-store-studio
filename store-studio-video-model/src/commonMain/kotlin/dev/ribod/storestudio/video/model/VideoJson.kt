package dev.ribod.storestudio.video.model

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The file is not a video this version can read. */
public class VideoFormatException(message: String) : Exception(message)

/** Reads and writes `*.video.json`. */
public object VideoJson {
    private const val LINE = 140
    private val json = Json { explicitNulls = false }

    public fun parse(text: String): JsonObject = try {
        json.parseToJsonElement(text) as? JsonObject
            ?: throw VideoFormatException("The file must contain one JSON object")
    } catch (e: SerializationException) {
        throw VideoFormatException("Not valid JSON: ${e.message?.lineSequence()?.first()}")
    }

    public fun decode(text: String): VideoProject = decode(parse(text))

    public fun decode(tree: JsonObject): VideoProject {
        val version = (tree["schemaVersion"] as? JsonPrimitive)?.content?.toIntOrNull()
        when {
            version == null -> throw VideoFormatException("schemaVersion is missing")

            version > VideoProject.SCHEMA_VERSION -> throw VideoFormatException(
                "This video was made with a newer Chameleon (format $version). Update it.",
            )
        }
        return try {
            read(tree)
        } catch (e: IllegalArgumentException) {
            throw VideoFormatException(explain(tree, e))
        }
    }

    // SerializationException is an IllegalArgumentException too
    private fun read(tree: JsonObject): VideoProject =
        json.decodeFromJsonElement(VideoProject.serializer(), tree)

    /** Names the element that is wrong by its id: the first one that cannot be read on its own. */
    private fun explain(tree: JsonObject, whole: IllegalArgumentException): String {
        for (track in (tree["tracks"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()) {
            for (list in listOf("items", "camera")) {
                for (item in (track[list] as? JsonArray).orEmpty()) {
                    val alone = JsonObject(
                        track - "camera" + ("items" to JsonArray(emptyList())) +
                            (list to JsonArray(listOf(item))),
                    )
                    failure(tree, alone)?.let { return "${idOf(item) ?: idOf(track)}: $it" }
                }
            }
            failure(tree, track)?.let { return "${idOf(track)}: $it" }
        }
        return firstLine(whole)
    }

    private fun failure(tree: JsonObject, track: JsonObject): String? = try {
        read(JsonObject(tree + ("tracks" to JsonArray(listOf(track)))))
        null
    } catch (e: IllegalArgumentException) {
        firstLine(e).takeIf { runCatching { read(JsonObject(tree - "tracks")) }.isSuccess }
    }

    private fun firstLine(e: Exception) = e.message.orEmpty().lineSequence().first()

    private fun idOf(element: JsonElement): String? =
        ((element as? JsonObject)?.get("id") as? JsonPrimitive)?.content

    /** Readable text where each short element takes one line, so Git shows only what changed. */
    public fun format(tree: JsonObject): String = buildString {
        write(tree, 0, "")
        append('\n')
    }

    private fun StringBuilder.write(element: JsonElement, indent: Int, prefix: String) {
        val flat = inline(element)
        val nested = element is JsonObject && element.values.any(::holdsObjects)
        val listOfObjects = holdsObjects(element)
        val fits = indent + prefix.length + flat.length <= LINE
        if (element is JsonPrimitive || (indent > 0 && fits && !listOfObjects && !nested)) {
            append(flat)
            return
        }
        val pad = " ".repeat(indent + 2)
        val (open, close) = if (element is JsonArray) "[" to "]" else "{" to "}"
        append(open)
        val parts = when (element) {
            is JsonArray -> element.map { "" to it }
            is JsonObject -> element.map { (k, v) -> "${JsonPrimitive(k)}: " to v }
            is JsonPrimitive -> emptyList()
        }
        parts.forEachIndexed { i, (key, value) ->
            append('\n').append(pad).append(key)
            write(value, indent + 2, key)
            if (i < parts.lastIndex) append(',')
        }
        if (parts.isNotEmpty()) append('\n').append(" ".repeat(indent))
        append(close)
    }

    private fun holdsObjects(element: JsonElement) =
        element is JsonArray && element.any { it is JsonObject }

    private fun inline(element: JsonElement): String = when (element) {
        is JsonPrimitive -> element.toString()

        is JsonArray -> element.joinToString(", ", "[", "]", transform = ::inline)

        is JsonObject ->
            if (element.isEmpty()) {
                "{}"
            } else {
                element.entries.joinToString(", ", "{ ", " }") { (k, v) ->
                    "${JsonPrimitive(k)}: ${inline(v)}"
                }
            }
    }
}
