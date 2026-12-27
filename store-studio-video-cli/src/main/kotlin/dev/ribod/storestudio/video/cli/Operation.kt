package dev.ribod.storestudio.video.cli

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File

/** One thing that can be done with videos. The commands and the MCP server publish the same list. */
class Operation(
    val name: String,
    val description: String,
    val params: List<Param> = emptyList(),
    val run: (VideoFolder, Args) -> Outcome,
)

enum class Kind(val json: String) { TEXT("string"), NUMBER("number"), OBJECT("object") }

class Param(
    val name: String,
    val description: String,
    val kind: Kind = Kind.TEXT,
    val required: Boolean = false,
)

/**
 * What an operation answers: a text and, sometimes, a picture. With [keepsRunning] the program has
 * to stay open for the answer to be useful.
 */
class Outcome(val text: String, val picture: File? = null, val keepsRunning: Boolean = false)

/** The values given to an operation, whether they come from a command line or from JSON. */
class Args(private val values: Map<String, JsonElement>) {
    fun text(name: String): String = optional(name) ?: throw VideoException("--$name is missing")

    fun optional(name: String): String? = (values[name] as? JsonPrimitive)?.content

    fun number(name: String): Double? = values[name]?.let {
        (it as? JsonPrimitive)?.content?.toDoubleOrNull()?.takeIf(Double::isFinite)
            ?: throw VideoException("--$name must be a number")
    }

    fun objectOf(name: String): JsonObject {
        val value = values[name] ?: throw VideoException("--$name is missing")
        return value as? JsonObject ?: throw VideoException("--$name must be a JSON object")
    }

    fun has(name: String): Boolean = name in values

    companion object {
        /** Reads `video --name value …`; the first loose word is the video. */
        fun parse(operation: Operation, words: List<String>): Args {
            val values = LinkedHashMap<String, JsonElement>()
            var i = 0
            while (i < words.size) {
                val word = words[i++]
                val name = if (word.startsWith(
                        "--",
                    )
                ) {
                    word.drop(2)
                } else {
                    operation.params.firstOrNull()?.name
                }
                val param = operation.params.firstOrNull { it.name == name }
                if (param == null || param.name in values) {
                    throw VideoException(
                        "${operation.name} does not use \"$word\"\n${usage(operation)}",
                    )
                }
                val raw = if (word.startsWith("--")) {
                    words.getOrNull(i++) ?: throw VideoException("$word needs a value")
                } else {
                    word
                }
                values[param.name] = when (param.kind) {
                    Kind.OBJECT -> parseObject(param.name, raw)

                    Kind.NUMBER -> JsonPrimitive(
                        raw.toDoubleOrNull() ?: throw VideoException("$word must be a number"),
                    )

                    Kind.TEXT -> JsonPrimitive(raw)
                }
            }
            return of(operation, values)
        }

        fun of(operation: Operation, values: Map<String, JsonElement>): Args {
            val unknown = values.keys - operation.params.map { it.name }.toSet()
            if (unknown.isNotEmpty()) {
                throw VideoException(
                    "${operation.name} does not use $unknown",
                )
            }
            operation.params.filter { it.required && it.name !in values }.forEach {
                throw VideoException("--${it.name} is missing\n${usage(operation)}")
            }
            return Args(values)
        }

        private fun parseObject(name: String, raw: String): JsonObject = try {
            Json.parseToJsonElement(raw).jsonObject
        } catch (e: SerializationException) {
            throw VideoException("--$name is not valid JSON: ${e.message?.lines()?.first()}")
        } catch (_: IllegalArgumentException) {
            throw VideoException("--$name must be a JSON object")
        }

        fun usage(operation: Operation): String = buildString {
            append("chameleon video ${operation.name}")
            operation.params.forEachIndexed { i, it ->
                val value = "<${it.kind.json}>"
                val shown = if (i == 0 && it.name == "video") "<video>" else "--${it.name} $value"
                append(if (it.required) " $shown" else " [$shown]")
            }
            append("\n  ${operation.description}")
            operation.params.forEach { append("\n    ${it.name}: ${it.description}") }
        }
    }
}

internal fun JsonObject.number(name: String): Double? = (this[name] as? JsonPrimitive)?.doubleOrNull
