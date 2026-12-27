package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.model.Problem
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Puts the value of each resource where the file names it. The engine and the browser get plain
 * texts and paths, so they do not need to know about the project; the file itself never changes.
 */
internal class ResourceRefs(private val resources: Resources?, private val locales: List<String>) {
    val problems = LinkedHashSet<Problem>()

    fun resolve(tree: JsonObject): JsonObject = visit(tree, "video", null) as JsonObject

    private fun visit(element: JsonElement, where: String, locale: String?): JsonElement =
        when (element) {
            is JsonArray -> JsonArray(element.map { visit(it, where, locale) })

            is JsonObject -> {
                val named = (element["resource"] as? JsonPrimitive)?.contentOrNull
                if (named != null) {
                    withArguments(element, named, where, locale)
                } else {
                    val id = element.idOrNull() ?: where
                    JsonObject(
                        element.mapValues { (key, value) ->
                            visit(value, id, if (key in locales) key else locale)
                        },
                    )
                }
            }

            is JsonPrimitive -> element.takeIf { it.isString }
                ?.let { ResourceRef.parse(it.content) }
                ?.let { value(it, element, where, locale, emptyList(), null) } ?: element
        }

    /** `{ "resource": "@plurals/days", "count": 3, "args": [3] }` */
    private fun withArguments(
        element: JsonObject,
        named: String,
        where: String,
        locale: String?,
    ): JsonElement {
        val ref = ResourceRef.parse(named)
        if (ref == null || element.keys.any { it !in setOf("resource", "count", "args") }) {
            problems += Problem(true, where, "\"$named\" is not a resource with count and args")
            return JsonPrimitive(named)
        }
        val args = (element["args"] as? JsonArray).orEmpty().filterIsInstance<JsonPrimitive>()
        return value(ref, JsonPrimitive(named), where, locale, args, element.number("count"))
    }

    private fun value(
        ref: ResourceRef,
        written: JsonPrimitive,
        where: String,
        locale: String?,
        args: List<JsonPrimitive>,
        count: Double?,
    ): JsonElement = try {
        val found = resources ?: throw VideoException(
            "$ref needs the project of the app: put the videos folder inside it or use --project",
        )
        fun one(locale: String) = JsonPrimitive(
            when (ref.type) {
                "color" -> found.color(ref)

                "string", "plurals" -> found.text(ref, locale, args, count) {
                    problems += Problem(false, where, it)
                }

                else ->
                    VideoFolder.RESOURCE +
                        found.file(ref, locale).relativeTo(found.root).invariantSeparatorsPath
            },
        )
        if (locale != null) {
            one(locale)
        } else {
            val all = locales.associateWith(::one)
            all.values.distinct().singleOrNull() ?: JsonObject(all)
        }
    } catch (e: VideoException) {
        problems += Problem(true, where, e.message!!)
        if (ref.type == "color") JsonPrimitive("#FF00FF") else written
    }
}
