package dev.ribod.storestudio.videos

import java.io.File
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/** One function on one device, or on a screen of its own, and in one language. */
internal class Clip(
    private val function: Method,
    private val options: StoreVideoClip,
    val device: ClipDevice?,
    val locale: String,
) {
    /** The name of its files. */
    val name = listOfNotNull(options.id, device?.id, locale).joinToString("-")
    val screen = (device?.screen ?: Screen()).with(options.screen)
    val qualifiers = screen.qualifiers(locale, device, options.dark)

    fun play(script: ClipScript) {
        try {
            function.invoke(null, script)
        } catch (e: InvocationTargetException) {
            throw e.targetException
        }
    }

    override fun toString(): String = name
}

/** What to record, as the task or the test says it in system properties. */
internal class ClipSettings(private val read: (String) -> String? = System::getProperty) {
    val folder get() = File(text("storestudio.clips"))
    val ffmpeg get() = text("storestudio.ffmpeg")

    fun clips(): List<Clip> {
        val classes = text("storestudio.clip.classes").split(File.pathSeparator).map(::File)
        val devices = list("storestudio.clip.devices").map { id ->
            requireNotNull(ClipDevice.entries.firstOrNull { it.id == id }) {
                "There is no device \"$id\": ${ClipDevice.entries.map { it.id }}"
            }
        }
        val functions = functions(classes)
        val only = list("storestudio.clip.only")
        only.firstOrNull { id -> functions.none { it.second.id == id } }?.let { id ->
            error("There is no clip \"$id\": ${functions.map { it.second.id }.distinct()}")
        }
        val clips = functions.filter { only.isEmpty() || it.second.id in only }
            .flatMap { (function, options) ->
                val languages = list("storestudio.clip.locales")
                    .filter { options.locales.isEmpty() || it in options.locales }
                val own = options.screen.widthDp > 0 && options.screen.heightDp > 0
                val screens = if (own) {
                    listOf(null)
                } else {
                    devices.filter { it.matches(options.devices, options.targets) }
                }
                screens.flatMap { screen ->
                    languages.map { Clip(function, options, screen, it) }
                }
            }
        clips.groupBy { it.name }.values.firstOrNull { it.size > 1 }?.let {
            error("Two functions record the clip \"${it.first().name}\"")
        }
        return clips.ifEmpty {
            error(
                "There is nothing to record: no @StoreVideoClip is for these devices and languages",
            )
        }
    }

    private fun functions(roots: List<File>): List<Pair<Method, StoreVideoClip>> {
        val mark = StoreVideoClip::class.java.name.replace('.', '/').toByteArray()
        return roots.flatMap { root ->
            root.walk().filter { it.extension == "class" && it.readBytes().contains(mark) }
                .map { it.relativeTo(root).invariantSeparatorsPath.removeSuffix(".class") }
        }.distinct().sorted().flatMap { path ->
            val type = Class.forName(path.replace('/', '.'), false, Clip::class.java.classLoader)
            type.declaredMethods.sortedBy { it.name }.mapNotNull { function ->
                function.getAnnotation(StoreVideoClip::class.java)?.let { function to it }
            }
        }.onEach { (function, options) ->
            val right = Modifier.isStatic(function.modifiers) &&
                Modifier.isPublic(function.modifiers) &&
                function.parameterTypes.toList() == listOf(ClipScript::class.java)
            check(right) {
                "${function.name} has to be a top-level function that is not private: " +
                    "@StoreVideoClip(\"${options.id}\") fun ClipScript.${function.name}() { … }"
            }
            check(Regex("[A-Za-z0-9_-]+").matches(options.id)) {
                "\"${options.id}\" can only have letters, numbers, - and _"
            }
        }.ifEmpty { error("There are no functions with @StoreVideoClip in src/videos/kotlin") }
    }

    private fun ByteArray.contains(other: ByteArray) =
        (0..size - other.size).any { at -> other.indices.all { this[at + it] == other[it] } }

    private fun text(name: String) = checkNotNull(read(name)) { "$name is missing" }

    private fun list(name: String) =
        read(name).orEmpty().split(',').map(String::trim).filter(String::isNotEmpty)
}
