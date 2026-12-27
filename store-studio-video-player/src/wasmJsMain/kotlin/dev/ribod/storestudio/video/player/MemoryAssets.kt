package dev.ribod.storestudio.video.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import dev.ribod.storestudio.video.engine.VideoAssets
import dev.ribod.storestudio.video.model.VideoJson
import dev.ribod.storestudio.video.model.VideoProject
import org.jetbrains.skia.Image

/** A picture of a clip: which file, how wide it was asked for and its number. */
internal data class Frame(val path: String, val width: Int, val step: Int)

/** Assets that the page sent. Clip frames are many, so only the ones needed around now are kept. */
internal class MemoryAssets : VideoAssets {
    private val images = HashMap<String, ImageBitmap>()
    private val fonts = HashMap<String, ByteArray>()
    private val families = HashMap<Pair<String, Int>, FontFamily>()
    private val videos = HashMap<String, VideoProject>()

    private class Loaded(val picture: ImageBitmap, var neededAt: Double) {
        val bytes = picture.width * picture.height * 4L
    }

    private val frames = HashMap<Frame, Loaded>()
    private val changes = HashMap<Pair<String, Int>, IntArray>()
    private var bytes = 0L

    /** How wide the frames of each clip are asked for. */
    var widths: Map<String, Int> = emptyMap()

    /** The second on screen. What is needed long before or after it is dropped first. */
    var now: Double = 0.0

    // A bitmap that is still on screen cannot be closed until another frame is drawn
    private val dropped = ArrayList<ImageBitmap>()

    /** Text already measured has to be measured again when a font arrives. */
    var fontCount: Int by mutableIntStateOf(0)
        private set

    override fun image(path: String): ImageBitmap? = images[path]

    override fun font(path: String, weight: Int): FontFamily? {
        val bytes = fonts[path] ?: return null
        return families.getOrPut(path to weight) {
            val axes = FontVariation.Settings(FontVariation.weight(weight.coerceIn(1, 1000)))
            FontFamily(
                Font("$path-$weight", bytes, FontWeight(weight), variationSettings = axes),
            )
        }
    }

    override fun clip(path: String, second: Double): ImageBitmap? {
        val wanted = frame(path, second)
        frames[wanted]?.let { return it.picture }
        // While it arrives, the closest one before it is better than a hole, at any size
        return frames.entries.filter { it.key.path == path && it.key.step <= step(second) }
            .maxWithOrNull(compareBy({ it.key.step }, { it.key.width }))?.value?.picture
    }

    /** The frame that shows [second]. The ones that repeat the one before are not asked for. */
    fun frame(path: String, second: Double): Frame {
        val width = widths[path] ?: 0
        val step = step(second)
        val known = changes[path to width] ?: return Frame(path, width, step)
        val at = known.asList().binarySearch(step)
        return Frame(path, width, known[(if (at >= 0) at else -at - 2).coerceAtLeast(0)])
    }

    fun addChanges(path: String, width: Int, steps: IntArray) {
        if (steps.isEmpty()) return
        changes[path to width] = steps
        val known = steps.toHashSet()
        drop { it.path == path && it.width == width && it.step !in known }
    }

    /** Remembers when [frame] is needed. True when it is here. */
    fun need(frame: Frame, second: Double): Boolean {
        val loaded = frames[frame] ?: return false
        if (loaded.neededAt < now || second < loaded.neededAt) loaded.neededAt = second
        return true
    }

    /** Whether more frames fit without dropping any that will be needed. */
    fun hasRoom(): Boolean = bytes < MAX_BYTES ||
        frames.values.filter { it.neededAt >= now }.sumOf { it.bytes } < MAX_BYTES

    override fun video(path: String): VideoProject? = videos[path]

    fun addVideo(path: String, text: String) {
        videos[path] = VideoJson.decode(text)
    }

    fun addImage(path: String, bytes: ByteArray) {
        images.put(path, decode(bytes))?.let(dropped::add)
    }

    fun addFont(path: String, bytes: ByteArray) {
        fonts[path] = bytes
        families.keys.removeAll { it.first == path }
        fontCount++
    }

    fun addFrame(frame: Frame, second: Double, data: ByteArray) {
        val loaded = Loaded(decode(data), second)
        frames.put(frame, loaded)?.let(::release)
        bytes += loaded.bytes
        while (bytes > MAX_BYTES && frames.size > 1) {
            val far = frames.entries.filter { it.key != frame }.maxBy { (_, it) ->
                // What was already seen goes before what is still to come
                if (it.neededAt < now) BEHIND + now - it.neededAt else it.neededAt - now
            }
            frames.remove(far.key)?.let(::release)
        }
    }

    private fun release(loaded: Loaded) {
        bytes -= loaded.bytes
        dropped += loaded.picture
    }

    private fun drop(which: (Frame) -> Boolean) {
        frames.keys.filter(which).forEach { frames.remove(it)?.let(::release) }
    }

    fun forget(path: String) {
        images.remove(path)?.let(dropped::add)
        if (fonts.remove(path) != null) {
            families.keys.removeAll { it.first == path }
            fontCount++
        }
        drop { it.path == path }
        changes.keys.removeAll { it.first == path }
    }

    fun closeDropped() {
        dropped.forEach { it.asSkiaBitmap().close() }
        dropped.clear()
    }

    private fun decode(bytes: ByteArray): ImageBitmap {
        val image = Image.makeFromEncoded(bytes)
        return image.toComposeImageBitmap().also {
            it.asSkiaBitmap().setImmutable()
            image.close()
        }
    }

    companion object {
        /** The preview has half of the usual frames; the export has all of them. */
        const val FPS = 30

        /** The sizes the server makes, as in `PreviewServer.kt`. */
        val WIDTHS = listOf(360, 540, 720, 1080, 1440, 1920)

        /** Decoded pictures. A browser tab may have 4 GB for everything. */
        private const val MAX_BYTES = 400_000_000L
        private const val BEHIND = 1e6

        fun step(second: Double): Int = (second * FPS + 1e-6).toInt()
    }
}
