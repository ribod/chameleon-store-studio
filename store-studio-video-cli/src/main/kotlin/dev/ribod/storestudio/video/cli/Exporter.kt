package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.engine.FrameRenderer
import dev.ribod.storestudio.video.model.VideoProject
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

private class Stopped : RuntimeException()

/** Where the time of an export goes, in nanoseconds of every worker together. */
class Timing {
    val reading = AtomicLong()
    val drawing = AtomicLong()
    val encoding = AtomicLong()
}

/**
 * Writes a video as an MP4: Compose draws each frame and ffmpeg joins them with the sound. Each of
 * the [workers] draws a stretch of the video, and the stretches are joined without encoding again.
 */
class Exporter(
    private val folder: VideoFolder,
    private val project: VideoProject,
    private val workers: Int = 1,
    /** Leaves what nobody paints transparent, in a `.mov` for other editors. */
    private val transparent: Boolean = false,
) {
    /** [from] and [to] export a part, [width] a smaller copy. */
    fun export(
        locale: String,
        out: File,
        from: Double = 0.0,
        to: Double = project.duration,
        width: Int = project.width,
        platform: Platform? = null,
        timing: Timing = Timing(),
        progress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): File {
        val fps = platform?.framesFor(project) ?: project.fps
        val errors = folder.check(project).filter { it.error }
        if (errors.isNotEmpty()) {
            throw VideoException(errors.joinToString("\n", transform = VideoFolder::line))
        }
        val all = (project.duration * fps).roundToInt()
        val first = (from * fps).roundToInt().coerceIn(0, all)
        val last = (to * fps).roundToInt().coerceIn(first, all)
        if (first == last) throw VideoException("There is nothing between $from and $to seconds")
        val target = out.absoluteFile.parentFile.apply { mkdirs() }
        val sound = Soundtrack.of(folder, project, locale)
        // Only a finished video takes the final name
        val partial = File(target, ".${out.nameWithoutExtension}.part.${out.extension}")
        val pieces = File(target, ".${out.name}.pieces")
        // Ctrl+C skips the finally
        val cleaning = Thread {
            partial.delete()
            pieces.deleteRecursively()
        }
        Runtime.getRuntime().addShutdownHook(cleaning)
        val job = Job(locale, width / 2 * 2, fps, platform, timing, progress, last - first)
        try {
            pieces.mkdirs()
            val drawn = job.draw(first, last, pieces, out.extension)
            join(drawn, sound, first.toDouble() / fps, last.toDouble() / fps, platform, partial)
            partial.replace(out)
        } finally {
            cleaning.run()
            // Too late when the program is already closing
            runCatching { Runtime.getRuntime().removeShutdownHook(cleaning) }
        }
        return out
    }

    private inner class Job(
        private val locale: String,
        private val width: Int,
        private val fps: Int,
        private val platform: Platform?,
        private val timing: Timing,
        private val progress: (Int, Int) -> Unit,
        private val total: Int,
    ) {
        private val done = AtomicInteger()

        @Volatile
        private var stopped = false

        fun draw(first: Int, last: Int, pieces: File, type: String): List<File> {
            // More stretches than workers: some scenes are much slower than others. Very short ones
            // would spend their time opening clips and warming up
            val most = ((last - first) / (fps * SHORTEST)).coerceAtLeast(1)
            val count = if (workers == 1) 1 else (workers * SHARES).coerceIn(1, most)
            val cuts = List(count + 1) { first + ((last - first).toLong() * it / count).toInt() }
            val files = List(count) { File(pieces, "$it.$type") }
            val threads = Executors.newFixedThreadPool(workers) { task ->
                Thread(task, "chameleon-draw").apply { isDaemon = true }
            }
            try {
                val next = AtomicInteger()
                val running = List(minOf(workers, count)) {
                    threads.submit {
                        // Each worker keeps its fonts, pictures and compiled shaders
                        val left = generateSequence { next.getAndIncrement().takeIf { it < count } }
                        renderer { assets, renderer ->
                            left.forEach { i ->
                                stretch(cuts[i], cuts[i + 1], files[i], assets, renderer)
                            }
                        }
                    }
                }
                val failures = running.mapNotNull {
                    (runCatching { it.get() }.exceptionOrNull() as? ExecutionException)?.cause
                }
                // The others only stopped because of the one that failed
                (failures.firstOrNull { it !is Stopped } ?: failures.firstOrNull())
                    ?.let { throw it }
            } finally {
                threads.shutdownNow()
            }
            return files
        }

        private fun renderer(work: (FileAssets, FrameRenderer) -> Unit) = try {
            FileAssets(folder, project).use { assets ->
                FrameRenderer(project, locale, assets, width, transparent, fast = FAST)
                    .use { work(assets, it) }
            }
        } catch (e: Throwable) {
            stopped = true
            throw e
        }

        private fun stretch(
            first: Int,
            last: Int,
            out: File,
            assets: FileAssets,
            renderer: FrameRenderer,
        ) {
            val log = File.createTempFile("chameleon", ".log")
            val read = assets.reading
            try {
                val process = ProcessBuilder(encoder(renderer, fps, platform, out))
                    .redirectError(log)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
                try {
                    process.outputStream.use { pipe ->
                        for (frame in first until last) write(frame, renderer, pipe)
                    }
                } catch (_: IOException) {
                    // ffmpeg stopped early; its log says why
                } catch (e: Throwable) {
                    process.destroyForcibly()
                    throw e
                }
                val sent = System.nanoTime()
                if (process.waitFor() != 0) throw Ffmpeg.failure(log)
                timing.encoding.addAndGet(System.nanoTime() - sent)
                timing.reading.addAndGet(assets.reading - read)
                timing.drawing.addAndGet(read - assets.reading)
            } finally {
                assets.closeClips()
                log.delete()
            }
        }

        private fun write(frame: Int, renderer: FrameRenderer, pipe: java.io.OutputStream) {
            if (stopped) throw Stopped()
            val started = System.nanoTime()
            val pixels = renderer.pixels(frame.toDouble() / fps)
            val drawn = System.nanoTime()
            pipe.write(pixels)
            timing.drawing.addAndGet(drawn - started)
            timing.encoding.addAndGet(System.nanoTime() - drawn)
            synchronized(this) { progress(done.incrementAndGet(), total) }
        }
    }

    private fun encoder(
        renderer: FrameRenderer,
        fps: Int,
        platform: Platform?,
        out: File,
    ): List<String> = buildList {
        add(Ffmpeg.ffmpeg)
        addAll(listOf("-v", "error", "-nostats", "-y", "-f", "rawvideo", "-pix_fmt", "bgra"))
        addAll(listOf("-s", "${renderer.width}x${renderer.height}", "-r", "$fps", "-i", "-"))
        if (transparent) {
            // Compose multiplies the colours by their transparency and video editors do not
            val marked = if (Ffmpeg.marksAlpha) "setparams=alpha_mode=premultiplied," else ""
            val straight = marked + "unpremultiply=inplace=1"
            addAll(listOf("-vf", "$straight,scale=out_color_matrix=bt709"))
            addAll(listOf("-c:v", "prores_ks", "-profile:v", "4444", "-pix_fmt", "yuva444p10le"))
        } else {
            // About 0.065 bits per pixel keeps text clean: 8 Mb/s for 1080x1920 at 60 fps
            val usual = renderer.width.toLong() * renderer.height * fps * 65 / 1000
            addAll(listOf("-vf", "scale=out_color_matrix=bt709:out_range=tv,format=yuv420p"))
            addAll(listOf("-c:v", Ffmpeg.videoEncoder))
            addAll(listOf("-b:v", "${platform?.rateFor(fps) ?: usual}"))
        }
        addAll(listOf("-colorspace", "bt709", "-color_primaries", "bt709", "-color_trc", "bt709"))
        add(out.path)
    }

    /** Puts the stretches one after another, as they are, and adds the sound. */
    private fun join(
        pieces: List<File>,
        sound: Soundtrack,
        from: Double,
        to: Double,
        platform: Platform?,
        out: File,
    ) {
        val list = File(pieces[0].parentFile, "list.txt")
        list.writeText(pieces.joinToString("\n") { "file '${it.name}'" })
        val heard = sound.sounds.mapNotNull {
            it to
                (sound.filter(it, from, to) ?: return@mapNotNull null)
        }
        Ffmpeg.run(
            buildList {
                add(Ffmpeg.ffmpeg)
                addAll(listOf("-v", "error", "-nostats", "-y", "-f", "concat", "-i", list.path))
                heard.forEach { (it, _) -> addAll(listOf("-i", it.file.path)) }
                addAll(listOf("-map", "0:v", "-c:v", "copy"))
                if (heard.isNotEmpty() && !transparent) {
                    addAll(listOf("-filter_complex", mix(heard.map { it.second }, to - from)))
                    addAll(listOf("-map", "[a]", "-c:a", "aac"))
                    addAll(listOf("-b:a", "${platform?.soundKilobits ?: 192}k"))
                }
                addAll(listOf("-movflags", "+faststart", out.path))
            },
        )
    }

    companion object {
        /** `STORESTUDIO_GPU=no` draws with the processor, as a server without a card does. */
        private val FAST = System.getenv("STORESTUDIO_GPU") != "no"

        /** Stretches for each worker. */
        private const val SHARES = 3

        /** Seconds worth giving to one worker. */
        private const val SHORTEST = 2

        /** Half of the cores: the other half encodes and reads clips. */
        val usualWorkers: Int by lazy {
            val most = if (FAST && FrameRenderer.hasCard) MOST_WITH_CARD else MOST_WORKERS
            (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, most)
        }

        /** Each one holds its own pictures and clips in memory. */
        private const val MOST_WORKERS = 4

        /** They share the card: a fourth one only takes memory. */
        private const val MOST_WITH_CARD = 3

        /** Joins sounds that are the inputs [first], [first] + 1… of ffmpeg in `[a]`, [seconds] long. */
        internal fun mix(filters: List<String>, seconds: Double, first: Int = 1): String {
            val each = filters.mapIndexed { i, it -> "[${i + first}:a]$it[a$i]" }
            val length = String.format(Locale.ROOT, "%.6f", seconds)
            // Without whole_dur the silence never ends, and sometimes ffmpeg does not either
            return each.joinToString(";") + ";" + filters.indices.joinToString("") { "[a$it]" } +
                "amix=inputs=${filters.size}:duration=longest:normalize=0,alimiter=limit=0.95:" +
                "level=0,apad=whole_dur=$length,atrim=duration=$length[a]"
        }
    }
}
