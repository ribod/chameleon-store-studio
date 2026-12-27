package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.engine.FrameRenderer
import dev.ribod.storestudio.video.engine.textBoxes
import dev.ribod.storestudio.video.model.Problem
import dev.ribod.storestudio.video.model.VideoProject
import java.io.File
import kotlin.math.abs

/** Parts of the picture, as fractions, that the buttons and texts of an app cover. */
class Margins(val top: Double, val bottom: Double, val left: Double, val right: Double)

/**
 * What a place asks of a video. Sizes, lengths and rates come from [source]; [margins] are only a
 * guide, because each app moves its buttons and the platforms do not promise fixed measures.
 */
class Platform(
    val id: String,
    private val name: String,
    /** The first one is the best. Another size of the same shape is scaled to it. */
    private val sizes: List<String>,
    private val seconds: ClosedFloatingPointRange<Double>,
    private val maxFps: Int,
    /** Megabits per second, up to 30 frames and above. */
    private val rate: Pair<Double, Double>,
    val soundKilobits: Int,
    private val maxMegabytes: Int? = null,
    private val margins: Margins? = null,
    private val note: String = "",
    private val source: String,
) {
    fun framesFor(project: VideoProject): Int = minOf(project.fps, maxFps)

    fun rateFor(fps: Int): Long = ((if (fps > 30) rate.second else rate.first) * 1_000_000).toLong()

    fun widthFor(project: VideoProject): Int? = sizeFor(project)?.first

    private fun sizeFor(project: VideoProject) = sizes.map(::pixels).firstOrNull { (w, h) ->
        abs(w.toDouble() / h - project.width.toDouble() / project.height) < SAME_SHAPE
    }

    /** The shape of the video that fits here: its own, or one of its formats. */
    fun formatOf(folder: VideoFolder, id: String): String? {
        val all = listOf(null) + folder.formats(id)
        if (all.none { sizeFor(folder.open(id, format = it).project) != null }) {
            throw VideoException(
                "$name takes ${sizes.joinToString(" or ")} and \"$id\" has no such shape. Make " +
                    "it with: chameleon video format $id --name ${this.id} --size ${sizes[0]}",
            )
        }
        return all.first { sizeFor(folder.open(id, format = it).project) != null }
    }

    fun check(folder: VideoFolder, project: VideoProject): List<Problem> = buildList {
        val where = project.id
        if (sizeFor(project) == null) {
            add(Problem(true, where, "$name takes ${sizes.joinToString(" or ")}"))
        }
        if (project.duration !in seconds) {
            val (from, to) = seconds.start.toInt() to seconds.endInclusive.toInt()
            add(Problem(true, where, "$name takes from $from to $to seconds"))
        }
        if (project.fps > maxFps) {
            add(Problem(false, where, "$name takes $maxFps frames per second; it is exported so"))
        }
        margins?.let { addAll(covered(folder, project, it)) }
    }

    private fun covered(folder: VideoFolder, project: VideoProject, free: Margins) =
        project.locales.flatMap { locale ->
            FileAssets(folder, project).use { assets ->
                FrameRenderer(project, locale, assets, width = 2).use { it.painter.textBoxes() }
            }.filterValues {
                it.top < free.top || it.bottom > 1 - free.bottom ||
                    it.left < free.left || it.right > 1 - free.right
            }.keys
        }.distinct().map { Problem(false, it, "the buttons of $name may cover part of this text") }

    /** Looks at the finished file, which is what will be uploaded. */
    fun verify(file: File) {
        val megabytes = file.length() / 1_000_000
        if (maxMegabytes != null && megabytes > maxMegabytes) {
            throw VideoException("$file has $megabytes MB and $name takes up to $maxMegabytes")
        }
    }

    override fun toString(): String = listOfNotNull(
        "$id: $name, ${sizes.joinToString(" or ")}",
        "${seconds.start.toInt()} to ${seconds.endInclusive.toInt()} s",
        "up to $maxFps fps",
        maxMegabytes?.let { "up to $it MB" },
        note.ifEmpty { null },
        source,
    ).joinToString(", ")

    private companion object {
        const val SAME_SHAPE = 0.004

        fun pixels(size: String) = size.split('x').map(String::toInt).let { (w, h) -> w to h }
    }
}

private const val APPLE = "https://developer.apple.com/help/app-store-connect/reference/" +
    "app-information/app-preview-specifications/"
private const val YOUTUBE = "https://support.google.com/youtube/answer/1722171"

private fun apple(id: String, device: String, vararg sizes: String) = Platform(
    id = id,
    name = "the App Store ($device)",
    sizes = sizes.toList(),
    seconds = 15.0..30.0,
    maxFps = 30,
    rate = 11.0 to 11.0,
    soundKilobits = 256,
    maxMegabytes = 500,
    source = APPLE,
)

val PLATFORMS: List<Platform> = listOf(
    Platform(
        id = "youtube",
        name = "YouTube",
        sizes = listOf("1920x1080", "2560x1440", "3840x2160"),
        seconds = 1.0..43_200.0,
        maxFps = 60,
        rate = 8.0 to 12.0,
        soundKilobits = 384,
        source = YOUTUBE,
    ),
    Platform(
        id = "youtube-shorts",
        name = "YouTube Shorts",
        sizes = listOf("1080x1920", "1080x1080"),
        seconds = 1.0..180.0,
        maxFps = 60,
        rate = 8.0 to 12.0,
        soundKilobits = 384,
        margins = Margins(top = 0.05, bottom = 0.25, left = 0.04, right = 0.04),
        source = "https://support.google.com/youtube/answer/15424877",
    ),
    Platform(
        id = "tiktok",
        name = "TikTok",
        sizes = listOf("1080x1920", "1080x1080", "1920x1080"),
        seconds = 1.0..600.0,
        maxFps = 60,
        rate = 8.0 to 12.0,
        soundKilobits = 256,
        maxMegabytes = 500,
        margins = Margins(top = 0.07, bottom = 0.25, left = 0.04, right = 0.04),
        source = "https://ads.tiktok.com/help/article/tiktok-auction-in-feed-ads",
    ),
    Platform(
        id = "play-store",
        name = "Google Play",
        sizes = listOf("1920x1080", "1080x1920"),
        seconds = 1.0..43_200.0,
        maxFps = 60,
        rate = 8.0 to 12.0,
        soundKilobits = 384,
        note = "uploaded to YouTube without ads; only the first 30 s play on their own, muted",
        source = "https://support.google.com/googleplay/android-developer/answer/9866151",
    ),
    apple("app-store-iphone", "iPhone", "886x1920", "1920x886"),
    apple("app-store-ipad", "iPad", "1200x1600", "1600x1200"),
    apple("app-store-mac", "Mac", "1920x1080"),
)

fun platform(id: String): Platform = PLATFORMS.firstOrNull { it.id == id }
    ?: throw VideoException("There is no \"$id\". Platforms: ${PLATFORMS.joinToString { it.id }}")
