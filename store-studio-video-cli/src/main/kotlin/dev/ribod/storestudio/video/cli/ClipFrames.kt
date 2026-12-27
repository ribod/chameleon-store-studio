package dev.ribod.storestudio.video.cli

import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Small pictures of a recording for the preview, made once with ffmpeg and kept in `build/`. */
class ClipFrames internal constructor(
    private val folder: VideoFolder,
    private val hasAlpha: (File) -> Boolean,
) : AutoCloseable {
    constructor(folder: VideoFolder) : this(folder, { Ffmpeg.probe(it).hasAlpha })

    internal val running = ConcurrentHashMap<File, Process>()
    private val alpha = ConcurrentHashMap<String, Boolean>()

    /**
     * Picture number [step] at 30 per second, or the last one, up to [width] pixels wide. Waits while
     * ffmpeg gets there.
     */
    fun picture(path: String, step: Int, width: Int = 540): File? {
        val source = folder.asset(path).takeIf { it.isFile } ?: return null
        val clip = VideoFolder.hash(source.path)
        val version = VideoFolder.hash("${source.length()} ${source.lastModified()}")
        val key = "$clip-$version"
        val target = File(folder.build, "preview/$key-$width")
        val type = if (source.extension == "mov" &&
            alpha.computeIfAbsent(key) { hasAlpha(source) }
        ) {
            "png"
        } else {
            "jpg"
        }
        val wanted = File(target, "%06d.$type".format(step))
        val done = File(target, "done")
        if (!done.exists()) start(clip, key, source, target, type, width)
        val limit = System.nanoTime() + WAIT
        while (!wanted.exists() && !done.exists() && System.nanoTime() < limit) {
            val process = running[target]
            if (process == null) {
                if (!done.exists()) return wanted.takeIf { it.exists() }
            } else if (!process.isAlive) {
                val ok = process.exitValue() == 0
                if (ok) finish(target)
                running.remove(target, process)
                if (!ok) return wanted.takeIf { it.exists() }
            } else {
                Thread.sleep(15)
            }
        }
        if (wanted.exists()) return wanted
        return target.listFiles { file ->
            file.extension == "jpg" || file.extension == "png"
        }?.maxByOrNull { it.name }
            ?.takeIf { done.exists() }
    }

    /**
     * The steps where the picture changes: an app is still most of the time, and the page does not
     * need to load the same picture again. Null while they are not known.
     */
    fun changes(path: String, width: Int): String? {
        val last = picture(path, Int.MAX_VALUE, width) ?: return null
        return File(last.parentFile, "done").takeIf { it.isFile }?.readText()
    }

    /** Leaves in `done` which pictures are not like the one before. */
    @Synchronized
    private fun finish(target: File) {
        val done = File(target, "done")
        if (done.exists() || !target.isDirectory) return
        var before = ByteArray(0)
        val steps = target.listFiles().orEmpty().filter { it.extension in setOf("jpg", "png") }
            .sortedBy { it.name }.filter { file ->
                val bytes = file.readBytes()
                (!bytes.contentEquals(before)).also { before = bytes }
            }
        val writing = File(target, "done.part")
        writing.writeText(steps.joinToString(",") { it.nameWithoutExtension.toInt().toString() })
        writing.renameTo(done)
    }

    @Synchronized
    private fun start(
        clip: String,
        key: String,
        source: File,
        target: File,
        type: String,
        width: Int,
    ) {
        if (running[target]?.isAlive == true || File(target, "done").exists()) return
        target.parentFile.listFiles { file ->
            file.isDirectory && file.name.startsWith("$clip-") && !file.name.startsWith("$key-")
        }.orEmpty().forEach { old ->
            running.remove(old)?.destroy()
            old.deleteRecursively()
        }
        alpha.keys.removeIf { it.startsWith("$clip-") && it != key }
        target.mkdirs()
        val process = ProcessBuilder(
            Ffmpeg.ffmpeg, "-v", "error", "-nostdin", "-y", "-i", source.path, "-an",
            "-vf", "fps=30:round=up:start_time=0,scale='min($width,iw)':-2", "-q:v", "3",
            "-start_number", "0", "-atomic_writing", "1", File(target, "%06d.$type").path,
        ).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        running[target] = process
        process.onExit().thenRun {
            if (process.exitValue() == 0) {
                runCatching { finish(target) }
            }
            running.remove(target, process)
        }
    }

    override fun close() {
        running.values.forEach { it.destroy() }
        running.clear()
    }

    private companion object {
        const val WAIT = 20_000_000_000L
    }
}
