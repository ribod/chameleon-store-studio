package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.engine.FrameRenderer
import dev.ribod.storestudio.video.model.TextTrack
import dev.ribod.storestudio.video.model.Timeline
import dev.ribod.storestudio.video.model.VideoProject
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.abs

/** What somebody approved of one video, in one format and one language. */
@Serializable
internal data class ApprovedVideo(
    val size: String,
    val duration: Double,
    val texts: List<String>,
    /** How the picture looks at some seconds. */
    val frames: Map<String, String>,
)

/**
 * `.store/videos.json`, next to the baseline of the screenshots. Videos are not in Git, so this is
 * what tells in a review that one of them looks or says something else.
 */
internal class VideoRegistry(private val folder: VideoFolder) {
    private val file = File(folder.root.absoluteFile.parentFile, ".store/videos.json")
    private val json = Json { prettyPrint = true }

    fun approve(id: String?): Outcome {
        val now = current(id)
        val others = approved().filterKeys { id != null && !it.belongsTo(id) }
        file.parentFile.mkdirs()
        val partial = File(file.parentFile, ".${file.name}.tmp")
        partial.writeText(json.encodeToString((others + now).toSortedMap().toMap()) + "\n")
        partial.replace(file)
        return Outcome("Approved ${now.size} videos in $file")
    }

    fun verify(id: String?): Outcome {
        val before = approved().filterKeys { id == null || it.belongsTo(id) }
        val now = current(id)
        val changes = (before.keys + now.keys).sorted().flatMap { name ->
            differences(before[name], now[name]).map { "$name: $it" }
        }
        if (changes.isEmpty()) return Outcome("The ${now.size} videos are as they were approved")
        throw VideoException(changes.joinToString("\n") + "\nLook at them and use approve")
    }

    private fun approved(): Map<String, ApprovedVideo> = if (!file.isFile) {
        emptyMap()
    } else {
        try {
            json.decodeFromString(file.readText())
        } catch (e: SerializationException) {
            throw VideoException("$file cannot be read: ${e.message?.lines()?.first()}")
        }
    }

    private fun String.belongsTo(id: String) = substringBefore('/') == id

    private fun current(id: String?): Map<String, ApprovedVideo> =
        (id?.let(::listOf) ?: folder.ids()).flatMap { video ->
            (listOf(null) + folder.formats(video)).flatMap { format ->
                val project = folder.load(video, format)
                val name = listOfNotNull(video, format).joinToString("/")
                project.locales.map { "$name/$it" to look(project, it) }
            }
        }.toMap()

    private fun look(project: VideoProject, locale: String): ApprovedVideo {
        val timeline = Timeline(project, locale)
        val texts = project.tracks.filterIsInstance<TextTrack>().flatMap { it.items }
            .sortedBy { it.start }.map { timeline.resolve(it.text) }
        val subtitles = SubtitleFile.lines(project, locale).orEmpty().map { it.text }
        val frames = FileAssets(folder, project).use { assets ->
            FrameRenderer(project, locale, assets, WIDTH).use { renderer ->
                List(FRAMES) { project.duration * (it + 0.5) / FRAMES }.associate { second ->
                    val shape = shape(renderer.pixels(second), renderer.width, renderer.height)
                    "%.2f".format(java.util.Locale.ROOT, second) to shape
                }
            }
        }
        return ApprovedVideo(project.size, project.duration, (texts + subtitles).distinct(), frames)
    }

    internal companion object {
        const val FRAMES = 8
        const val WIDTH = 180
        private const val CELLS = 8

        /** Parts of the picture that may differ between two computers. */
        private const val TOLERANCE = 0.01

        /** Steps of 255 that two computers may draw differently: a Mac makes letters a bit thicker. */
        private const val SAME = 10

        fun differences(before: ApprovedVideo?, now: ApprovedVideo?): List<String> {
            if (before == null) return listOf("it is new")
            if (now == null) return listOf("it is not there any more")
            return buildList {
                if (before.size != now.size) add("its size was ${before.size} and is ${now.size}")
                if (before.duration != now.duration) {
                    add("it lasted ${before.duration} s and lasts ${now.duration}")
                }
                (before.texts - now.texts.toSet()).forEach { add("it does not say \"$it\"") }
                (now.texts - before.texts.toSet()).forEach { add("it now says \"$it\"") }
                val seconds = before.frames.filter { (second, shape) ->
                    now.frames[second]?.let { distance(shape, it) > TOLERANCE } ?: false
                }.keys
                if (seconds.isNotEmpty()) add("it looks different at ${seconds.joinToString()} s")
            }
        }

        /** The mean colour of each of 8 x 8 cells, as RRGGBB one after another. */
        fun shape(bgra: ByteArray, width: Int, height: Int): String {
            val sums = LongArray(CELLS * CELLS * 3)
            val count = IntArray(CELLS * CELLS)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    val cell = y * CELLS / height * CELLS + x * CELLS / width
                    val at = (y * width + x) * 4
                    for (i in 0..2) sums[cell * 3 + i] += bgra[at + 2 - i].toLong() and 255
                    count[cell]++
                }
            }
            return sums.indices.joinToString("") {
                "%02x".format(sums[it] / maxOf(1, count[it / 3]))
            }
        }

        /** How many cells have another colour, from 0 to 1. */
        private fun distance(a: String, b: String): Double {
            if (a.length != b.length) return 1.0
            fun channels(cell: String) = cell.chunked(2).map { it.toInt(16) }
            val different = a.chunked(6).zip(b.chunked(6)).count { (x, y) ->
                channels(x).zip(channels(y)).any { (m, n) -> abs(m - n) > SAME }
            }
            return different / (CELLS * CELLS).toDouble()
        }
    }
}
