package dev.ribod.storestudio.idea.io

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.intellij.openapi.project.Project
import dev.ribod.storestudio.idea.model.VideoEntry
import dev.ribod.storestudio.idea.model.VideoFile
import dev.ribod.storestudio.idea.model.VideoState
import java.io.File

/** Reads the videos of every module and what was exported of them. Pure I/O, not for the EDT. */
public object VideoReader {

    private const val SUFFIX = ".video.json"

    // Names go into Gradle arguments and file paths, so nothing else is accepted
    private val SAFE_NAME = Regex("[A-Za-z0-9_][A-Za-z0-9._-]*")

    public fun loadAll(project: Project): List<VideoEntry> =
        StoreArtifactReader.discoverModuleDirs(project) { jsonFiles(videosDir(it)).isNotEmpty() }
            .flatMap { (moduleName, moduleDir) -> loadModule(moduleName, moduleDir) }

    internal fun loadModule(moduleName: String, moduleDir: File): List<VideoEntry> {
        val dir = videosDir(moduleDir)
        val sourcesChanged = listOf("assets", "clips")
            .flatMap { File(dir, it).walk().filter(File::isFile).toList() }
            .maxOfOrNull { it.lastModified() } ?: 0L
        return jsonFiles(dir).map { json ->
            val name = json.name.removeSuffix(SUFFIX)
            val broken = VideoEntry(moduleName, moduleDir, json, name)
            try {
                read(broken, maxOf(sourcesChanged, json.lastModified()))
            } catch (e: Exception) {
                // Anything can be in a file that is being edited; it gets a row, not a broken tab
                broken.copy(problem = e.message?.lineSequence()?.first() ?: "Cannot be read")
            }
        }
    }

    /** Folder of the videos: what Gradle wrote in `build/store/videos/index.json`, else `videos`. */
    internal fun videosDir(moduleDir: File): File {
        val index = File(moduleDir, "build/store/videos/index.json")
        val configured = if (index.isFile && index.length() > 0L) {
            runCatching {
                val root = JsonParser.parseString(index.readText())
                root.takeIf { it.isJsonObject }?.asJsonObject
                    ?.get("directory")?.takeIf { it.isJsonPrimitive }?.asString
            }.getOrNull()?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val resolved = when (configured) {
            null -> null
            "." -> moduleDir
            else -> moduleDir.childWithin(configured)
        }
        return resolved ?: File(moduleDir, "videos")
    }

    private fun jsonFiles(dir: File): List<File> = dir
        .listFiles { file -> file.isFile && file.name.endsWith(SUFFIX) }
        .orEmpty().sortedBy { it.name }

    private fun read(entry: VideoEntry, changed: Long): VideoEntry {
        require(SAFE_NAME.matches(entry.name)) {
            "Rename the file: use only letters, digits, dots, dashes and underscores"
        }
        val root = JsonParser.parseString(entry.jsonFile.readText())
        require(root.isJsonObject) { "The file must contain one JSON object" }
        val video = root.asJsonObject
        val id = video.text("id")
        require(SAFE_NAME.matches(id)) { "\"id\" has characters that a file name cannot have" }
        val locales = requireNotNull(video.get("locales")?.takeIf { it.isJsonArray }) {
            "\"locales\" must be a list of languages"
        }.asJsonArray.map { it.asString }
        val formats = video.get("formats")?.let {
            require(it.isJsonObject) { "\"formats\" must be an object" }
            it.asJsonObject.keySet().toList()
        }.orEmpty()
        require((locales + formats).all(SAFE_NAME::matches)) {
            "A language or format has characters that a file name cannot have"
        }
        val duration = requireNotNull(video.get("duration")) { "\"duration\" is missing" }
        val output = File(entry.moduleDir, "build/store/videos")
        val files = (listOf(null) + formats).flatMap { format ->
            locales.map { locale ->
                val file =
                    File(output, listOfNotNull(id, format, locale).joinToString("-") + ".mp4")
                val state = when {
                    !file.isFile -> VideoState.NOT_EXPORTED
                    changed > file.lastModified() -> VideoState.OUT_OF_DATE
                    else -> VideoState.EXPORTED
                }
                VideoFile(locale, format, file, state)
            }
        }
        return entry.copy(
            size = video.text("size"),
            duration = duration.asDouble,
            locales = locales,
            formats = formats,
            files = files,
        )
    }

    private fun JsonObject.text(key: String): String =
        requireNotNull(get(key)?.takeIf { it.isJsonPrimitive }) { "\"$key\" is missing" }.asString
}
