package dev.ribod.storestudio.video.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The same video in another shape, for example wide for YouTube. Clips, texts, languages and times
 * are written once; [changes] has only what is different, by the id of the track, element or camera
 * key. A null takes a field away, and a null in place of the fields takes the whole element away.
 */
@Serializable
public data class VideoFormat(
    val size: String? = null,
    val duration: Double? = null,
    val fps: Int? = null,
    /** Shows the app on this device. See [VideoProject.device]. */
    val device: DeviceFrame? = null,
    val changes: Map<String, JsonObject?> = emptyMap(),
)

/** The names of the formats of a video, without the one it is written in. */
public fun JsonObject.formatNames(): List<String> =
    (this["formats"] as? JsonObject)?.keys.orEmpty().toList()

/** The video as it is in the format [name], or the video itself without a name. */
public fun JsonObject.inFormat(name: String?): JsonObject {
    val base = JsonObject(this - "formats")
    if (name == null) return base
    val format = (this["formats"] as? JsonObject)?.get(name) as? JsonObject
        ?: throw VideoFormatException("There is no format \"$name\". Formats: ${formatNames()}")
    val changes = (format["changes"] as? JsonObject).orEmpty()
    val used = mutableSetOf<String>()

    fun visit(element: JsonElement): JsonElement? {
        val node = element as? JsonObject ?: return element
        val lists = listOf("items", "camera").mapNotNull { key ->
            (node[key] as? JsonArray)?.let { key to JsonArray(it.mapNotNull(::visit)) }
        }
        val whole = JsonObject(node + lists)
        val id = (node["id"] as? JsonPrimitive)?.content
        val change = changes[id] ?: return whole
        used += id!!
        return (change as? JsonObject)?.let { whole.with(it) }
    }

    val tracks = JsonArray((base["tracks"] as? JsonArray).orEmpty().mapNotNull(::visit))
    (changes.keys - used).firstOrNull()?.let {
        throw VideoFormatException("The format \"$name\" changes \"$it\", which does not exist")
    }
    return base.with(JsonObject(format - "changes" + ("tracks" to tracks)))
}

/** [values] on top of this. A null takes the field away. */
public fun JsonObject.with(values: JsonObject): JsonObject =
    JsonObject((this + values).filterValues { it !is JsonNull })
