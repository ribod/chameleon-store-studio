package dev.ribod.storestudio.video.cli

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Puts the device and the languages of the video in the names of its clips: with
 * `"src": "clips/plan-{device}-{locale}.mov"` one line covers every recording.
 */
internal fun JsonObject.withNames(locales: List<String>): JsonObject {
    val clips = this["clips"] as? JsonObject ?: return this
    val device = (this["device"] as? JsonPrimitive)?.contentOrNull ?: "phone"
    fun named(path: String) = path.replace(DEVICE, device)
    val named = clips.mapValues { (_, clip) ->
        val src = (clip as? JsonObject)?.get("src")
        val value = when (src) {
            is JsonPrimitive -> {
                val path = named(src.content)
                if (LOCALE in path) {
                    JsonObject(locales.associateWith { JsonPrimitive(path.replace(LOCALE, it)) })
                } else {
                    JsonPrimitive(path)
                }
            }

            is JsonObject -> JsonObject(
                src.mapValues { (_, it) ->
                    if (it is JsonPrimitive) JsonPrimitive(named(it.content)) else it
                },
            )

            else -> return@mapValues clip
        }
        JsonObject(clip + ("src" to value))
    }
    return JsonObject(this + ("clips" to JsonObject(named)))
}

private const val DEVICE = "{device}"
private const val LOCALE = "{locale}"
