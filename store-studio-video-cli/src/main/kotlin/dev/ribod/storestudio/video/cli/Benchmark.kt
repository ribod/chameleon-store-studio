package dev.ribod.storestudio.video.cli

import java.io.File
import java.util.Locale
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors

private const val WARM_UP = 0.5

/** Seconds of each part. */
private const val PART = 1.0

/** Measures short parts spread over the video, because some scenes cost much more than others. */
internal fun benchmark(folder: VideoFolder, args: Args): Outcome {
    val project = folder.load(args.text("video"), args.optional("format"))
    val locale = args.optional("locale") ?: project.locales.first()
    val length = (args.number("seconds") ?: 8.0).coerceIn(1.0 / project.fps, project.duration)
    val parts = (length / PART).toInt().coerceAtLeast(1)
    val part = length / parts
    val out = File.createTempFile("chameleon", ".mp4")
    try {
        val workers = args.number("workers")?.toInt() ?: Exporter.usualWorkers
        // The first frames also load Skia, fonts and compiled code
        Exporter(folder, project).export(locale, out, 0.0, minOf(WARM_UP, project.duration))
        val timing = Timing()
        val started = System.nanoTime()
        // Each worker takes parts, as in a whole export
        val threads = Executors.newFixedThreadPool(workers.coerceIn(1, parts))
        val sizes = try {
            List(parts) { i ->
                threads.submit<Long> {
                    val from = (project.duration - part) * (i + 0.5) / parts
                    val file = File.createTempFile("chameleon", ".mp4")
                    try {
                        Exporter(folder, project)
                            .export(locale, file, from, from + part, timing = timing).length()
                    } finally {
                        file.delete()
                    }
                }
            }.map {
                try {
                    it.get()
                } catch (e: ExecutionException) {
                    throw e.cause ?: e
                }
            }
        } finally {
            threads.shutdownNow()
        }
        val total = System.nanoTime() - started
        val frames = (length * project.fps).toInt().coerceAtLeast(1)
        fun each(nanos: Long) = "%.1f ms".format(Locale.ROOT, nanos / 1e6 / frames)
        fun each(part: java.util.concurrent.atomic.AtomicLong) = each(part.get())
        val whole = total / 1e9 * project.duration / length
        val megabytes = sizes.sum() / 1e6 * project.duration / length
        val system = listOf("os.name", "os.arch").joinToString(" ") { System.getProperty(it) }
        return Outcome(
            """
            ${project.id} ${project.size}, ${project.fps} fps, $locale
            Computer: $system, ${Runtime.getRuntime().availableProcessors()} cores, $workers workers, ${Ffmpeg.videoEncoder}
            Each frame: ${each(total)}
            Work of each frame: clips ${each(
                timing.reading,
            )}, drawing ${each(timing.drawing)}, encoder ${each(timing.encoding)}
            Whole video: about ${whole.toInt()} s and ${megabytes.toInt()} MB, for each language
            """.trimIndent(),
        )
    } finally {
        out.delete()
    }
}
