package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.model.with
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.round

// Changes work on the JSON itself and not on the decoded video, so whatever is not touched stays
// exactly as the person wrote it.

private val LISTS = listOf("items", "camera")

internal fun JsonElement.idOrNull(): String? =
    ((this as? JsonObject)?.get("id") as? JsonPrimitive)?.content

private fun JsonObject.list(name: String): List<JsonElement> = (this[name] as? JsonArray).orEmpty()

/** Replaces the element called [id], or removes it when [change] returns null. */
internal fun JsonObject.changing(id: String, change: (JsonObject) -> JsonObject?): JsonObject {
    var found = false
    fun visit(element: JsonElement): JsonElement? {
        val node = element as? JsonObject ?: return element
        if (node.idOrNull() == id) {
            found = true
            return change(node)
        }
        val lists = LISTS.filter {
            it in node
        }.associateWith { JsonArray(node.list(it).mapNotNull(::visit)) }
        return JsonObject(node + lists)
    }
    val tracks = JsonArray(list("tracks").mapNotNull(::visit))
    if (!found) throw VideoException("There is no element \"$id\"")
    return JsonObject(this + ("tracks" to tracks))
}

/** [values] on top of the element. A null takes the field away. */
internal fun JsonObject.merged(values: JsonObject): JsonObject = with(values)

private fun JsonObject.objectAt(name: String): JsonObject =
    this[name] as? JsonObject ?: JsonObject(emptyMap())

/** Changes the format [name], or makes it. Null in place of the new value takes it away. */
internal fun JsonObject.changingFormat(
    name: String,
    change: (JsonObject) -> JsonObject?,
): JsonObject {
    val formats = objectAt("formats")
    val new = change(formats.objectAt(name))
    val all = if (new == null) formats - name else formats + (name to new)
    return if (all.isEmpty()) {
        JsonObject(this - "formats")
    } else {
        JsonObject(this + ("formats" to JsonObject(all)))
    }
}

/** What the format [name] does with the element [id]. Its nulls stay: they take fields away. */
internal fun JsonObject.changingInFormat(
    name: String,
    id: String,
    values: JsonObject?,
): JsonObject {
    if (name !in objectAt("formats")) throw VideoException("There is no format \"$name\"")
    return changingFormat(name) { format ->
        val changes = format.objectAt("changes")
        val new = if (values == null) JsonNull else JsonObject(changes.objectAt(id) + values)
        JsonObject(format + ("changes" to JsonObject(changes + (id to new))))
    }
}

internal fun JsonObject.adding(track: String, list: String, item: JsonObject): JsonObject {
    val key = if (list == "camera") "at" else "start"
    val named = if (item.idOrNull() !=
        null
    ) {
        item
    } else {
        JsonObject(mapOf("id" to freeId(track)) + item)
    }
    return changing(track) { node ->
        val items = (node.list(list) + named).sortedBy { (it as? JsonObject)?.number(key) ?: 0.0 }
        JsonObject(node + (list to JsonArray(items)))
    }
}

/** Moves an element and keeps its length. */
internal fun JsonObject.movingTo(id: String, start: Double): JsonObject = changing(id) { node ->
    val at = node.number("at")
    val from = node.number("start")
    when {
        at != null -> JsonObject(node + ("at" to seconds(start)))

        from != null -> {
            val end = start + (node.number("end") ?: from) - from
            JsonObject(node + ("start" to seconds(start)) + ("end" to seconds(end)))
        }

        else -> throw VideoException("\"$id\" is a track; only its elements have a time")
    }
}

/** `2.4` and not `2.4000000000000004`. */
internal fun seconds(value: Double): JsonPrimitive {
    val short = round(value * 1000) / 1000
    return if (short ==
        short.toLong().toDouble()
    ) {
        JsonPrimitive(short.toLong())
    } else {
        JsonPrimitive(short)
    }
}

private fun JsonObject.freeId(prefix: String): JsonPrimitive {
    val used = list("tracks").flatMap { track ->
        LISTS.flatMap { (track as? JsonObject)?.list(it).orEmpty() }
    }.mapNotNull { it.idOrNull() }.toSet()
    return JsonPrimitive(generateSequence(1) { it + 1 }.map { "$prefix-$it" }.first { it !in used })
}
