package dev.ribod.storestudio.video.cli

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File

/**
 * The marks and the places of the elements that a clip recorded from composables has next to it, in
 * `<name>.clip.json`. What the video writes for the same name wins.
 */
internal class ClipNotes(private val folder: VideoFolder) {
    fun addTo(video: JsonObject, onlyUsed: Boolean = true): JsonObject {
        val clips = video["clips"] as? JsonObject ?: return video
        // A recording knows every element of the app; exports only need the ones it names
        val used = if (onlyUsed) HashSet<String>().also { names(video["tracks"], it) } else null
        return JsonObject(
            video + (
                "clips" to JsonObject(
                    clips.mapValues {
                        complete(it.value, used)
                    },
                )
                ),
        )
    }

    private fun complete(clip: JsonElement, used: Set<String>?): JsonElement {
        if (clip !is JsonObject) return clip
        val byLocale = when (val src = clip["src"]) {
            is JsonPrimitive -> mapOf(null to notes(src))
            is JsonObject -> src.mapValues { notes(it.value) }
            else -> return clip
        }
        if (byLocale.values.all { it == null }) return clip
        val added = listOf("marks", "zones").associateWith { group ->
            val own = clip[group] as? JsonObject ?: JsonObject(emptyMap())
            val names = byLocale.values.flatMap { (it?.get(group) as? JsonObject)?.keys.orEmpty() }
            JsonObject(
                names.distinct().filter { used == null || it in used }.associateWith { name ->
                    val values = byLocale.mapValues {
                        (it.value?.get(group) as? JsonObject)?.get(name)
                    }
                    values[null] ?: JsonObject(
                        values.entries.mapNotNull { (locale, value) ->
                            value?.let { locale!! to it }
                        }
                            .toMap(),
                    )
                } + own,
            )
        }
        val device = byLocale.values.firstNotNullOfOrNull { it?.get("device") }
        return JsonObject(clip + added + listOfNotNull(device?.let { "device" to it }) + own(clip))
    }

    /** What the video says about the device of a clip wins. */
    private fun own(clip: JsonObject) = listOfNotNull(clip["device"]?.let { "device" to it })

    private fun notes(src: JsonElement): JsonObject? {
        val path = (src as? JsonPrimitive)?.contentOrNull ?: return null
        val file = runCatching { folder.asset(path) }.getOrNull() ?: return null
        val notes = File(file.parentFile, "${file.nameWithoutExtension}.clip.json")
        if (!notes.isFile) return null
        return try {
            Json.parseToJsonElement(notes.readText()) as? JsonObject
        } catch (e: SerializationException) {
            throw VideoException("$notes cannot be read: ${e.message}")
        }
    }

    private fun names(element: JsonElement?, into: MutableSet<String>) {
        when (element) {
            is JsonObject -> element.forEach { (key, value) ->
                if (key in NAMING && value is JsonPrimitive && value.isString) into += value.content
                names(value, into)
            }

            is JsonArray -> element.forEach { names(it, into) }

            else -> Unit
        }
    }

    private companion object {
        val NAMING = setOf("from", "zone", "focus")
    }
}
