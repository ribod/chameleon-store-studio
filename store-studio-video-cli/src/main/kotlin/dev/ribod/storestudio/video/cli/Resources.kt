package dev.ribod.storestudio.video.cli

import com.ibm.icu.text.PluralRules
import com.ibm.icu.util.ULocale
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.util.IllegalFormatException
import java.util.Locale

/** `@string/name` or `Res.string.name`, with the module in front when several have that name. */
internal data class ResourceRef(
    val module: String?,
    val compose: Boolean,
    val type: String,
    val name: String,
) {
    override fun toString() = (module?.let { "$it#" } ?: "") +
        if (compose) "Res.$type.$name" else "@$type/$name"

    companion object {
        private val PATTERN = Regex(
            "(?:(:[\\w.:-]*)#)?(?:@(string|plurals|drawable|mipmap|font|color)/([\\w.]+)" +
                "|Res\\.(string|plurals|drawable|font)\\.(\\w+))",
        )

        fun parse(text: String): ResourceRef? {
            val (module, android, name, compose, member) =
                PATTERN.matchEntire(text)?.destructured ?: return null
            return ResourceRef(
                module.ifEmpty { null },
                compose.isNotEmpty(),
                android + compose,
                name + member,
            )
        }
    }
}

/** The texts, colours, pictures and fonts of the app the video is about. */
internal class Resources(val root: File, videos: File) {
    val sets: List<ResourceSet> by lazy { findResourceSets(root) }
    private val own = generateSequence(videos) { it.parentFile }
        .takeWhile { it != root.parentFile }.toList()
    private val read = HashMap<File, Pair<Long, Map<String, ResourceValue>>>()

    private class Found<T>(val set: ResourceSet, val qualifiers: Qualifiers, val value: T)

    /** [warn] is told when [locale] has no translation. */
    fun text(
        ref: ResourceRef,
        locale: String,
        args: List<JsonPrimitive> = emptyList(),
        count: Double? = null,
        warn: (String) -> Unit = {},
    ): String {
        val value = value(ref, locale, warn)
        if (ref.type == "string") return format(ref, value.text, locale, args)
        val number = count ?: throw VideoException("$ref is a plural and needs a count")
        val form = PluralRules.forLocale(ULocale.forLanguageTag(locale)).select(number)
        val text = value.forms[form] ?: value.forms["other"]
            ?: throw VideoException("$ref has no \"other\" text")
        val whole = JsonPrimitive(if (number % 1 == 0.0) number.toLong() else number)
        return format(ref, text, locale, args.ifEmpty { listOf(whole) })
    }

    /** `#RRGGBB` or `#AARRGGBB`. */
    fun color(ref: ResourceRef): String = color(ref, 0)

    private fun color(ref: ResourceRef, turns: Int): String {
        val text = value(ref, "").text
        ResourceRef.parse(text)?.let { next ->
            if (turns > MAX_TURNS) throw VideoException("$ref names itself")
            return color(next, turns + 1)
        }
        return fullColor(text)
            ?: throw VideoException("$ref is \"$text\", which is not a fixed colour")
    }

    /** The picture or font that [locale] uses, the sharpest one. */
    fun file(ref: ResourceRef, locale: String): File {
        val all = sets.filter { it.compose == ref.compose }.flatMap { set ->
            set.folder.listFiles().orEmpty().filter { it.isDirectory }
                .map { it to Qualifiers(it.name) }.filter { it.second.type == ref.type }
                .flatMap { (folder, qualifiers) ->
                    folder.listFiles().orEmpty()
                        .filter { it.name.removeSuffix(".9.png").substringBefore('.') == ref.name }
                        .map { Found(set, qualifiers, it) }
                }
        }
        return choose(ref, all, locale).value
    }

    /** Whether [file] is inside a resource folder. Nothing else of the project can be read. */
    fun owns(file: File) = sets.any { file.toPath().startsWith(it.folder.toPath()) }

    /** Every resource of [type] whose name or value contains [text], with its value or file. */
    fun search(text: String, type: String? = null): List<Pair<ResourceRef, String>> =
        sets.flatMap { set ->
            fun ref(type: String, name: String) = ResourceRef(set.module, set.compose, type, name)
            folders(set).filter { it.second.locale.isEmpty() }.flatMap { (folder, qualifiers) ->
                if (qualifiers.type == "values") {
                    folder.xmlFiles().flatMap { values(it, set.compose).entries }
                        .map { (key, value) ->
                            ref(value.type, key.substringAfter('/')) to
                                (value.forms["other"] ?: value.text)
                        }
                } else if (qualifiers.type in FILE_TYPES) {
                    folder.listFiles().orEmpty().filter { it.isFile }.map {
                        ref(qualifiers.type, it.name.substringBefore('.')) to it.name
                    }
                } else {
                    emptyList()
                }
            }
        }.filter { (ref, _) -> type == null || ref.type == type }
            .filter { (ref, value) -> "$ref  $value".contains(text, ignoreCase = true) }
            .distinct().sortedBy { "${it.first}  ${it.second}" }

    private fun value(
        ref: ResourceRef,
        locale: String,
        warn: (String) -> Unit = {},
    ): ResourceValue {
        val all = sets.filter { it.compose == ref.compose }.flatMap { set ->
            folders(set).filter { it.second.type == "values" }.flatMap { (folder, qualifiers) ->
                folder.xmlFiles().mapNotNull { file ->
                    values(file, set.compose)["${ref.type}/${ref.name}"]
                        ?.let { Found(set, qualifiers, it) }
                }
            }
        }
        val chosen = choose(ref, all, locale)
        if (locale.isNotEmpty() && chosen.qualifiers.locale.isEmpty()) {
            val language = locale.substringBefore('-')
            val translated = sets.filter { it.module == chosen.set.module }.flatMap(::folders)
                .map { it.second }.filter { it.type == "values" && it.locale.isNotEmpty() }
                .map { it.locale.substringBefore('-') }.toSet()
            // Nothing says which language the default folder has. English without a folder is
            // surely it; the others are reported when the module does have a folder for them
            if (language in translated || (language != "en" && translated.isNotEmpty())) {
                warn("$ref has no text for $locale; the default one is used")
            }
        }
        return chosen.value
    }

    private fun <T> choose(ref: ResourceRef, all: List<Found<T>>, locale: String): Found<T> {
        val usable = all.filter { !it.qualifiers.special }
            .filter { ref.module == null || it.set.module == ref.module }
        val modules = usable.map { it.set.module }.distinct()
        // As in Android, what the module itself says goes first
        val mine = modules.firstOrNull { module ->
            usable.any { found -> found.set.module == module && isOwn(found.set) }
        }
        val module = mine ?: modules.singleOrNull() ?: throw VideoException(
            if (modules.isEmpty()) {
                "there is no $ref in the project"
            } else {
                "$ref is in ${modules.sorted().joinToString()}: write ${modules.min()}#$ref"
            },
        )
        val inside = usable.filter { it.set.module == module }
        val best = bestLocale(inside.map { it.qualifiers.locale }.toSet(), locale)
            ?: throw VideoException("$ref has nothing for $locale and no default")
        return inside.filter { it.qualifiers.locale == best }.maxWith(
            compareBy(
                { it.set.rank },
                { it.qualifiers.density },
                { it.qualifiers.version },
            ),
        )
    }

    private fun isOwn(set: ResourceSet) = set.folder.parentFile.parentFile.parentFile in own

    private fun folders(set: ResourceSet): List<Pair<File, Qualifiers>> =
        set.folder.listFiles().orEmpty().filter { it.isDirectory }
            .map { it to Qualifiers(it.name) }.filter { !it.second.special }

    private fun File.xmlFiles() =
        listFiles().orEmpty().filter { it.extension == "xml" }.sortedBy { it.name }

    @Synchronized
    private fun values(file: File, compose: Boolean): Map<String, ResourceValue> {
        val stamp = file.lastModified() xor (file.length() shl 40)
        read[file]?.takeIf { it.first == stamp }?.let { return it.second }
        return readValues(file, compose).also { read[file] = stamp to it }
    }

    private fun format(
        ref: ResourceRef,
        text: String,
        locale: String,
        args: List<JsonPrimitive>,
    ): String {
        if (args.isEmpty()) return text
        if (ref.compose) {
            return Regex("%(\\d+)\\$[ds]").replace(text) {
                args.getOrNull(it.groupValues[1].toInt() - 1)?.content ?: it.value
            }
        }
        val values = args.map<JsonPrimitive, Any> { arg ->
            if (arg.isString) arg.content else arg.longOrNull ?: arg.doubleOrNull ?: arg.content
        }
        return try {
            String.format(Locale.forLanguageTag(locale), text, *values.toTypedArray())
        } catch (e: IllegalFormatException) {
            throw VideoException("$ref does not accept these args: ${e.message}")
        }
    }

    companion object {
        private const val MAX_TURNS = 8
        private val FILE_TYPES = setOf("drawable", "mipmap", "font")

        /** The project that contains [videos], or null when it is not inside a Gradle build. */
        fun around(videos: File): Resources? =
            generateSequence(videos) { it.parentFile }.firstOrNull(::isGradleRoot)
                ?.let { Resources(it, videos) }
    }
}

/** Android also writes colours with one digit per channel. */
internal fun fullColor(text: String): String? {
    val hex = text.removePrefix("#")
    if (!text.startsWith("#") || hex.any { it.digitToIntOrNull(16) == null }) return null
    return when (hex.length) {
        3, 4 -> "#" + hex.map { "$it$it" }.joinToString("")
        6, 8 -> text
        else -> null
    }
}
