package dev.ribod.storestudio.videos

import androidx.compose.ui.geometry.Rect
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.Locale

/** What the script named and where every element was, in seconds and fractions of the screen. */
internal class ClipNotes(private val device: String?) {
    private val marks = LinkedHashMap<String, Double>()
    private val zones = sortedMapOf<String, MutableList<Pair<Double, List<Double>>>>()

    fun mark(name: String, second: Double) {
        check(name !in marks) { "The mark \"$name\" is used twice" }
        marks[name] = second.short()
    }

    fun place(name: String, second: Double, at: Rect) {
        val rect = listOf(at.left, at.top, at.width, at.height).map { it.toDouble().short() }
        if (rect[2] <= 0 || rect[3] <= 0) return
        val known = zones.getOrPut(name, ::mutableListOf)
        if (known.lastOrNull()?.second != rect) known += second.short() to rect
    }

    fun json(): String {
        val marks = JsonObject(marks.mapValues { JsonPrimitive(it.value) })
        val zones = zones.entries.joinToString(",\n") { (name, keys) ->
            val list = keys.map { (t, rect) -> JsonArray((listOf(t) + rect).map(::JsonPrimitive)) }
            "    ${JsonPrimitive(name)}: ${JsonArray(list)}"
        }
        val from = device?.let { "  \"device\": ${JsonPrimitive(it)},\n" }.orEmpty()
        return "{\n$from  \"marks\": $marks,\n  \"zones\": {\n$zones\n  }\n}\n"
    }

    private fun Double.short() = String.format(Locale.ROOT, "%.4f", this).toDouble()
}
