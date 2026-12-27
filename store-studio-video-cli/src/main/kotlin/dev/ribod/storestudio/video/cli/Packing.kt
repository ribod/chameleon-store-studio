package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.model.VideoJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** One file with a video and all it needs, to open it in another project. */
internal const val PACK_SUFFIX = ".video.zip"

/** Texts, colours and pictures of the app are copied: the other project does not have them. */
internal fun pack(folder: VideoFolder, id: String, target: File?): Outcome {
    val files = sortedMapOf<String, ByteArray>()
    val media = sortedMapOf<String, File>()
    val missing = sortedSetOf<String>()

    fun video(name: String) {
        if (name + VideoFolder.SUFFIX in files) return
        val tree = folder.withoutResources(name) { path ->
            val file = folder.asset(path)
            "assets/app/${VideoFolder.hash(path)}-${file.name}".also { media[it] = file }
        }
        files[name + VideoFolder.SUFFIX] = VideoJson.format(tree).toByteArray()
        (listOf(null) + folder.formats(name)).forEach { format ->
            folder.files(folder.open(name, format = format).project).map { it.second }
                .filterNot { it.startsWith(VideoFolder.RESOURCE) }
                .forEach { path ->
                    if (VideoFolder.isVideo(path)) {
                        video(path.removeSuffix(VideoFolder.SUFFIX))
                    } else {
                        val file = folder.asset(path)
                        if (file.isFile) media[path] = file else missing += path
                        val notes = path.substringBeforeLast('.') + ".clip.json"
                        folder.asset(notes).takeIf { it.isFile }?.let { media[notes] = it }
                    }
                }
        }
    }
    video(id)
    val out = target ?: File(folder.build, id + PACK_SUFFIX)
    out.absoluteFile.parentFile.mkdirs()
    ZipOutputStream(out.outputStream().buffered()).use { zip ->
        files.forEach { (path, bytes) ->
            zip.putNextEntry(ZipEntry(path))
            zip.write(bytes)
        }
        media.forEach { (path, file) ->
            zip.putNextEntry(ZipEntry(path))
            file.inputStream().use { it.copyTo(zip) }
        }
    }
    val left = missing.joinToString("") { "\nIt was not there and did not go in: $it" }
    return Outcome("$out\n${files.size + media.size} files$left")
}

/** Nothing is written if a file with the same name says something else, unless [replace]. */
internal fun unpack(
    folder: VideoFolder,
    from: File,
    replace: Boolean,
    most: Long = MOST_BYTES,
): Outcome {
    if (!from.isFile) throw VideoException("There is no file $from")
    ZipFile(from).use { zip ->
        val entries = zip.entries().asSequence().filterNot { it.isDirectory }.toList()
        // asset() refuses the paths that leave the folder, but it also finds the files of the app
        entries.firstOrNull { it.name.startsWith(VideoFolder.RESOURCE) }?.let {
            throw VideoException("\"${it.name}\" is outside the videos folder")
        }
        val targets = entries.associateWith { folder.asset(it.name) }
        val videos = entries.map { it.name }.filter { VideoFolder.isVideo(it) && '/' !in it }
        if (videos.isEmpty()) throw VideoException("$from has no video")
        val taken = targets.filter { (entry, file) ->
            file.exists() && zip.getInputStream(entry).use { new ->
                !file.isFile || file.inputStream().use { !same(it, new) }
            }
        }.values
        if (taken.isNotEmpty() && !replace) {
            throw VideoException(
                "Nothing was written. These files are already here with other content:\n" +
                    taken.joinToString("\n") + "\nUse --replace yes to write over them",
            )
        }
        // Everything is read before the first file changes, so a broken pack leaves things as they were
        folder.build.mkdirs()
        val waiting = Files.createTempDirectory(folder.build.toPath(), "unpack").toFile()
        try {
            var left = most
            val ready = targets.entries.mapIndexed { i, (entry, file) ->
                val copy = File(waiting, "$i")
                zip.getInputStream(entry).use { new ->
                    copy.outputStream().use { left -= new.copyAtMost(left, it) }
                }
                copy to file
            }
            ready.forEach { (copy, file) ->
                file.parentFile.mkdirs()
                copy.replace(file)
            }
        } finally {
            waiting.deleteRecursively()
        }
        return Outcome(videos.joinToString("\n") { "Opened ${folder.asset(it)}" })
    }
}

/** A small file can unpack to fill the disk. */
private const val MOST_BYTES = 8L shl 30

private fun java.io.InputStream.copyAtMost(limit: Long, out: java.io.OutputStream): Long {
    val buffer = ByteArray(1 shl 16)
    var copied = 0L
    while (true) {
        val size = read(buffer)
        if (size < 0) return copied
        copied += size
        if (copied > limit) throw VideoException("It is too large to open")
        out.write(buffer, 0, size)
    }
}

private fun same(a: java.io.InputStream, b: java.io.InputStream): Boolean {
    while (true) {
        val part = a.readNBytes(1 shl 16)
        if (!part.contentEquals(b.readNBytes(1 shl 16))) return false
        if (part.isEmpty()) return true
    }
}

/** Changes the paths of resources in a tree that already has their values. */
internal fun JsonElement.withPaths(change: (String) -> String): JsonElement = when (this) {
    is JsonArray -> JsonArray(map { it.withPaths(change) })

    is JsonObject -> JsonObject(mapValues { it.value.withPaths(change) })

    is JsonPrimitive -> if (isString && content.startsWith(VideoFolder.RESOURCE)) {
        JsonPrimitive(change(content))
    } else {
        this
    }
}

private val VIDEO = Param("video", "Name of the video, without .video.json", required = true)

internal val PACKING_OPERATIONS = listOf(
    Operation(
        "pack",
        "Puts a video in one file with everything it needs, for another project: sounds, " +
            "pictures, fonts, recorded clips and the texts of the app in each language.",
        listOf(VIDEO, Param("out", "File to write, build/store/videos/<video>$PACK_SUFFIX")),
    ) { folder, args -> pack(folder, args.text("video"), args.optional("out")?.let(::File)) },
    Operation(
        "unpack",
        "Opens in this project a file made by pack.",
        listOf(
            Param("file", "The file made by pack", required = true),
            Param("replace", "yes to write over files with other content"),
        ),
    ) { folder, args ->
        unpack(folder, File(args.text("file")), args.optional("replace") == "yes")
    },
)
