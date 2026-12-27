package dev.ribod.storestudio.video.cli

import com.ibm.icu.util.ULocale
import java.io.File

/** One `res` or `composeResources` folder. A `debug` one covers `main`, as in a debug build. */
internal class ResourceSet(val module: String, val compose: Boolean, val folder: File) {
    private val source = folder.parentFile.name
    val rank = when {
        source.contains("debug", ignoreCase = true) -> 2
        source == "main" || source.endsWith("Main") -> 0
        else -> 1
    }
}

/** What the name of a resource folder says: `drawable-es-rMX-night-xxhdpi`. */
internal class Qualifiers(folder: String) {
    val type = folder.substringBefore('-')

    /** `es`, `es-MX`, or empty for the default one. */
    val locale: String
    val density: Int
    val version: Int

    /** Dark theme, screen sizes, orientation… A video has none of them. */
    val special: Boolean

    init {
        val parts = folder.split('-').drop(1).toMutableList()
        locale = takeLocale(parts)
        density = parts.firstNotNullOfOrNull(DENSITIES::get) ?: DEFAULT_DENSITY
        version = parts.firstNotNullOfOrNull { VERSION.matchEntire(it)?.groupValues?.get(1) }
            ?.toInt() ?: 0
        special = parts.any { it !in DENSITIES && !VERSION.matches(it) }
    }

    private fun takeLocale(parts: MutableList<String>): String {
        val first = parts.firstOrNull() ?: return ""
        if (first.startsWith("b+")) {
            return parts.removeAt(0).removePrefix("b+").replace('+', '-')
        }
        if (first == "car" || !Regex("[a-z]{2,3}").matches(first)) return ""
        parts.removeAt(0)
        val region = parts.firstOrNull()?.takeIf { Regex("r[A-Z]{2}").matches(it) } ?: return first
        parts.removeAt(0)
        return "$first-${region.drop(1)}"
    }

    private companion object {
        const val DEFAULT_DENSITY = 160
        val VERSION = Regex("v(\\d+)")
        val DENSITIES = mapOf(
            "ldpi" to 120, "mdpi" to 160, "tvdpi" to 213, "hdpi" to 240, "xhdpi" to 320,
            "xxhdpi" to 480, "xxxhdpi" to 640, "nodpi" to 700, "anydpi" to 800,
        )
    }
}

/** The one of [available] that Android would choose for [locale]; empty is the default folder. */
internal fun bestLocale(available: Collection<String>, locale: String): String? {
    val language = locale.substringBefore('-')
    val parent = when {
        language == "es" && locale !in setOf("es", "es-ES", "es-419") -> "es-419"
        language == "pt" && locale !in setOf("pt", "pt-BR", "pt-PT") -> "pt-PT"
        language == "en" && locale !in setOf("en", "en-US", "en-001") -> "en-001"
        else -> null
    }
    fun script(tag: String) = ULocale.addLikelySubtags(ULocale.forLanguageTag(tag)).script
    val relatives = available.filter {
        it.substringBefore('-') == language && script(it) == script(locale)
    }.sorted()
    return listOfNotNull(locale, parent, language).firstOrNull { it in relatives }
        ?: relatives.firstOrNull() ?: "".takeIf { it in available }
}

/**
 * The resource folders of every module of a Gradle build, found on disk: no build is needed and a
 * change in `strings.xml` is seen at once.
 *
 * shortcut: resources of published libraries (AAR) are not here; read them from Gradle if needed.
 */
internal fun findResourceSets(root: File): List<ResourceSet> = root.walkTopDown()
    .onEnter { folder ->
        folder == root || (
            !folder.name.startsWith(".") && folder.name !in SKIPPED && !isGradleRoot(folder) &&
                folder.parentFile.name !in RESOURCE_FOLDERS
            )
    }
    .filter {
        it.isDirectory && it.name in RESOURCE_FOLDERS && it.parentFile.parentFile?.name == "src"
    }
    .filterNot { it.parentFile.name.contains("test", ignoreCase = true) }
    .map { folder ->
        val module = folder.parentFile.parentFile.parentFile.relativeTo(root)
        val path = ":" + module.invariantSeparatorsPath.replace('/', ':')
        ResourceSet(path, folder.name == "composeResources", folder.canonicalFile)
    }.toList()

internal fun isGradleRoot(folder: File) =
    listOf("settings.gradle.kts", "settings.gradle").any { File(folder, it).isFile }

private val RESOURCE_FOLDERS = setOf("res", "composeResources")
private val SKIPPED = setOf("build", "node_modules", "out")
