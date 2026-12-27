package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.model.AudioTrack
import dev.ribod.storestudio.video.model.DeviceTrack
import dev.ribod.storestudio.video.model.Localized
import dev.ribod.storestudio.video.model.Problem
import dev.ribod.storestudio.video.model.VideoFormatException
import dev.ribod.storestudio.video.model.VideoJson
import dev.ribod.storestudio.video.model.VideoProject
import dev.ribod.storestudio.video.model.check
import dev.ribod.storestudio.video.model.formatNames
import dev.ribod.storestudio.video.model.inFormat
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** A video with the resources of the app already in place. */
class LoadedVideo(val project: VideoProject, val tree: JsonObject, val problems: List<Problem>)

/**
 * The folder with the `*.video.json` files of a project and their `assets/`. The texts and pictures
 * of the app come from the Gradle project around it, or from [app] when it lives somewhere else.
 */
class VideoFolder(folder: File, app: File? = null) {
    val root: File = folder.canonicalFile
    internal val resources: Resources? =
        app?.canonicalFile?.let { Resources(it, root) } ?: Resources.around(root)

    /** Copies and exports go here: it is not part of the project and Git ignores it. */
    val build: File = File(root.parentFile ?: root, "build/store/videos")

    fun ids(): List<String> = root.listFiles().orEmpty()
        .filter { it.name.endsWith(SUFFIX) }.map { it.name.removeSuffix(SUFFIX) }.sorted()

    fun file(id: String): File {
        if (!Regex("[A-Za-z0-9_-]+").matches(id)) {
            throw VideoException("\"$id\" is not a video name: use letters, numbers, - and _")
        }
        return File(root, id + SUFFIX)
    }

    /** A file named by a video. It has to be inside the folder, whatever the JSON says. */
    fun asset(path: String): File {
        if (path.startsWith(RESOURCE)) return resource(path.removePrefix(RESOURCE))
        val file = File(root, path).canonicalFile
        if (File(path).isAbsolute || !file.toPath().startsWith(root.toPath())) {
            throw VideoException("\"$path\" is outside the videos folder")
        }
        return file
    }

    private class RenderedVector(
        val stamp: Long,
        val colors: Map<ResourceRef, String>,
        val target: File,
    )

    private val vectors = HashMap<File, RenderedVector>()

    /** A picture or font of the app. A vector is drawn as a PNG, kept in `build/`. */
    @Synchronized
    private fun resource(path: String): File {
        val found = resources ?: throw VideoException("There is no app project for \"$path\"")
        val file = File(found.root, path).canonicalFile
        if (!found.owns(file)) throw VideoException("\"$path\" is not a resource of the app")
        if (file.extension != "xml") return file
        val stamp = file.lastModified() xor (file.length() shl 40)
        vectors[file]?.takeIf { cached ->
            cached.stamp == stamp && cached.target.isFile &&
                cached.colors.all { (ref, hex) ->
                    runCatching { found.color(ref) }.getOrNull() == hex
                }
        }?.let { return it.target }
        val colors = LinkedHashMap<ResourceRef, String>()
        val png = VectorPicture(file) { ref ->
            found.color(ref).also { colors[ref] = it }
        }.png()
        val target = File(build, "resources/${hash(path)}-${file.nameWithoutExtension}.png")
        if (!target.isFile || !target.readBytes().contentEquals(png)) {
            val previous = target.lastModified()
            target.parentFile.mkdirs()
            target.writeBytes(png)
            if (target.lastModified() <= previous) target.setLastModified(previous + 1000)
        }
        vectors[file] = RenderedVector(stamp, colors, target)
        return target
    }

    fun text(id: String): String {
        val file = file(id)
        if (!file.isFile) {
            throw VideoException(
                "There is no video \"$id\" in $root. Videos: ${ids().ifEmpty {
                    "none"
                }}",
            )
        }
        return file.readText()
    }

    /** Fails when a resource of the app is missing: nobody wants "@string/title" on a video. */
    fun load(id: String, format: String? = null): VideoProject =
        open(id, format = format).also { video ->
            val errors = video.problems.filter { it.error }
            if (errors.isNotEmpty()) {
                throw VideoException(errors.joinToString("\n", transform = ::line))
            }
        }.project

    /** [locales] are those of the video that has this one inside. */
    fun open(
        id: String,
        locales: List<String> = emptyList(),
        format: String? = null,
    ): LoadedVideo = openText(text(id), format, locales)

    /** [text] is the content of a video file, already read. */
    fun openText(
        text: String,
        format: String?,
        locales: List<String> = emptyList(),
        onlyUsed: Boolean = true,
    ): LoadedVideo =
        open(readable { VideoJson.parse(text).inFormat(format) }, locales, format, onlyUsed)

    /** A video used as a clip. It follows the format of the outer one when it has it. */
    fun openFile(
        path: String,
        locales: List<String>,
        format: String? = null,
        onlyUsed: Boolean = true,
    ): LoadedVideo {
        val tree = readable { VideoJson.parse(text(path.removeSuffix(SUFFIX))) }
        return open(
            tree.inFormat(format?.takeIf { it in tree.formatNames() }),
            locales,
            format,
            onlyUsed,
        )
    }

    /** The video with the values of the app written in it. [file] says where each file goes. */
    internal fun withoutResources(id: String, file: (String) -> String): JsonObject {
        val tree = readable { VideoJson.parse(text(id)) }
        val refs = ResourceRefs(resources, open(id).project.locales)
        val resolved = refs.resolve(tree)
        refs.problems.filter { it.error }.takeIf { it.isNotEmpty() }?.let {
            throw VideoException(it.joinToString("\n", transform = ::line))
        }
        return resolved.withPaths(file) as JsonObject
    }

    fun formats(id: String): List<String> = readable { VideoJson.parse(text(id)).formatNames() }

    private fun open(
        tree: JsonObject,
        outer: List<String> = emptyList(),
        format: String? = null,
        onlyUsed: Boolean = true,
    ): LoadedVideo {
        val own = (tree["locales"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        val locales = (own + outer).distinct()
        val refs = ResourceRefs(resources, locales)
        val resolved = refs.resolve(tree.withNames(locales))
        val complete = ClipNotes(this).addTo(resolved, onlyUsed)
        val project = readable { VideoJson.decode(complete) }.copy(format = format)
        return LoadedVideo(project, complete, refs.problems.toList())
    }

    /** The videos that [project] uses as clips, and the ones inside those. */
    fun inner(project: VideoProject): Map<String, VideoProject> {
        val found = LinkedHashMap<String, VideoProject>()
        fun visit(video: VideoProject) {
            video.clips.values.flatMap { it.src.all() }.filter(::isVideo).forEach { path ->
                if (path !in found && asset(path).isFile) {
                    found[path] = openFile(path, project.locales, project.format).project
                    visit(found.getValue(path))
                }
            }
        }
        visit(project)
        return found
    }

    private fun innerProblems(project: VideoProject): List<Problem> {
        val videos = try {
            inner(project)
        } catch (e: VideoException) {
            return listOf(Problem(true, "clips", e.message!!))
        }
        val onPhone = project.tracks.filterIsInstance<DeviceTrack>().flatMap { it.items }
            .filter { item -> project.clips[item.clip]?.src?.all().orEmpty().any(::isVideo) }
            .map { Problem(true, it.id, "a phone cannot show another video yet") }
        return onPhone + videos.flatMap { (path, video) ->
            // The languages that matter are those of the video that will be exported
            val own = (
                openFile(path, project.locales, project.format).problems +
                    files(video).mapNotNull(::missing) +
                    video.copy(locales = project.locales).check()
                )
                .map { it.copy(where = "$path: ${it.where}") }
            val loop = Problem(true, path, "it ends up inside itself").takeIf {
                path in inner(video)
            }
            val sound = Problem(false, path, "its sound is not heard here; add it to this video")
                .takeIf { video.tracks.any { it is AudioTrack } }
            own + listOfNotNull(loop, sound)
        }
    }

    private fun missing(file: Pair<String, String>): Problem? {
        val (where, path) = file
        val found = try {
            asset(path).isFile
        } catch (e: VideoException) {
            return Problem(true, where, e.message!!)
        }
        return if (found) null else Problem(true, where, "the file $path $MISSING")
    }

    fun check(video: LoadedVideo): List<Problem> = video.problems + check(video.project)

    /** The video and each of its formats, which can be wrong on their own. */
    private fun checkAll(tree: JsonObject): List<Problem> = readable {
        (listOf(null) + tree.formatNames()).flatMap { format ->
            check(open(tree.inFormat(format), format = format)).map { it.inside(format) }
        }.distinct()
    }

    /** Checks the file and that everything it names is there. */
    fun check(project: VideoProject): List<Problem> {
        val missing = files(project).mapNotNull(::missing)
        if (missing.isNotEmpty()) return project.check() + missing.distinct()
        return project.check() + innerProblems(project)
    }

    /** Every file a video needs, with the element that asks for it. */
    fun files(project: VideoProject): List<Pair<String, String>> = buildList {
        fun all(where: String, value: Localized<String>?) {
            value ?: return
            // A resource that was not found has its own message
            value.all().filter { ResourceRef.parse(it) == null }.forEach { add(where to it) }
        }
        all("font", project.font)
        project.clips.forEach { (id, clip) -> all(id, clip.src) }
        project.tracks.filterIsInstance<dev.ribod.storestudio.video.model.SubtitleTrack>()
            .forEach { all(it.id, it.font) }
        project.tracks.flatMap { it.items }.forEach { item ->
            when (item) {
                is dev.ribod.storestudio.video.model.MediaItem -> all(item.id, item.image)
                is dev.ribod.storestudio.video.model.TextItem -> all(item.id, item.font)
                is dev.ribod.storestudio.video.model.AudioItem -> all(item.id, item.src)
            }
        }
    }

    private var expected: String? = null
    private var written: String? = null

    /**
     * Runs operations only if the file is still the one of [hash] when they change it. It answers
     * with what they did and with the hash of the file they left.
     */
    @Synchronized
    fun <T> expecting(hash: String, run: () -> T): Pair<T, String> = try {
        expected = hash
        written = null
        run() to (written ?: hash)
    } finally {
        expected = null
    }

    /**
     * Changes a video. The file stays as it was when the change cannot be read, adds an error, or
     * when somebody else saved it since [expected] was read.
     */
    @Synchronized
    fun edit(
        id: String,
        expected: String? = this.expected,
        accepts: (Problem) -> Boolean = { false },
        change: (JsonObject) -> JsonObject,
    ): String {
        val before = unchanged(id, expected)
        val tree = readable { VideoJson.parse(before) }
        val known = runCatching { checkAll(tree) }.getOrDefault(emptyList())
        val after = change(tree)
        val added = checkAll(after)
            .filter { it.error && it !in known && !accepts(it) }
        if (added.isNotEmpty()) {
            throw VideoException(
                "Nothing was changed:\n" + added.joinToString("\n", transform = ::line),
            )
        }
        return save(id, before, VideoJson.format(after))
    }

    /**
     * Puts back [text], a whole earlier content of the file, exactly as it was written. Only for
     * undo, so it may bring back mistakes the file already had.
     */
    @Synchronized
    fun restore(id: String, expected: String, text: String): String {
        readable { VideoJson.parse(text) }
        return save(id, unchanged(id, expected), text)
    }

    internal fun unchanged(id: String, expected: String? = this.expected): String {
        val before = text(id)
        if (expected != null && expected != hash(before)) {
            throw ConflictException("The file changed outside the editor. Load it again.")
        }
        return before
    }

    private fun save(id: String, before: String, text: String): String {
        if (text != before) {
            backup(id, before)
            if (text(id) != before) {
                throw ConflictException("The file is being changed. Try again.")
            }
            write(file(id), text)
        }
        return hash(text).also { written = it }
    }

    @Synchronized
    fun create(id: String, tree: JsonObject) {
        val file = file(id)
        if (file.exists()) throw VideoException("There is already a video \"$id\"")
        checkAll(tree)
        root.mkdirs()
        write(file, VideoJson.format(tree))
    }

    private fun backup(id: String, text: String) {
        val folder = File(build, "backups").apply { mkdirs() }
        File(folder, "$id-${System.currentTimeMillis()}$SUFFIX").writeText(text)
        folder.listFiles().orEmpty()
            .filter { it.name.removeSuffix(SUFFIX).substringBeforeLast('-') == id }
            .sortedByDescending { it.name }.drop(MAX_BACKUPS).forEach(File::delete)
    }

    private fun write(file: File, text: String) {
        val temporary = File(file.parentFile, ".${file.name}.tmp").apply { writeText(text) }
        Files.move(
            temporary.toPath(),
            file.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    }

    companion object {
        const val SUFFIX = ".video.json"

        /** In front of the path of a file of the app, once its resource has been found. */
        internal const val RESOURCE = "resource:"
        private const val MISSING = "is missing"

        /** A file that can still be recorded or copied. */
        internal fun isMissingFile(problem: Problem) = problem.message.endsWith(MISSING)
        private const val MAX_BACKUPS = 30

        fun Problem.inside(format: String?) =
            if (format == null) this else copy(where = "$format/$where")

        fun isVideo(path: String) = path.endsWith(SUFFIX)

        private fun Localized<String>.all() = listOfNotNull(shared) + byLocale.values

        fun hash(text: String): String = MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)

        fun line(problem: Problem): String =
            "${if (problem.error) "error" else "warning"}: ${problem.where}: ${problem.message}"

        private fun <T> readable(read: () -> T): T = try {
            read()
        } catch (e: VideoFormatException) {
            throw VideoException(e.message!!)
        }
    }
}
