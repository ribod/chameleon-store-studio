@file:OptIn(ExperimentalComposeUiApi::class)

package dev.ribod.storestudio.video.player

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.window.ComposeViewport
import dev.ribod.storestudio.video.engine.VideoFrame
import dev.ribod.storestudio.video.engine.VideoPainter
import dev.ribod.storestudio.video.engine.zonesAt
import dev.ribod.storestudio.video.model.VideoFormatException
import dev.ribod.storestudio.video.model.VideoJson
import dev.ribod.storestudio.video.model.VideoProject

/**
 * The canvas. The page owns the time and the files: it says which second to show and hands over
 * the bytes of each asset; the canvas only draws.
 */
internal class Player {
    private var project by mutableStateOf<VideoProject?>(null)
    private var locale by mutableStateOf("")
    private var second by mutableStateOf(0.0)

    /** Another second, drawn below the one on screen. */
    private var coming by mutableStateOf<Double?>(null)

    /** Changes when an asset arrives, so the same second is drawn again with it. */
    private var loaded by mutableIntStateOf(0)
    private var videos by mutableIntStateOf(0)
    private var painter: VideoPainter? = null
    private val assets = MemoryAssets()
    private var canvas = Size.Zero

    /** What the widths of the clips were measured for. */
    private var measured: Any? = null

    fun mount(element: String) = ComposeViewport(viewportContainerId = element) {
        val fonts = LocalFontFamilyResolver.current
        val current = project
        if (current != null) {
            val chosen = locale
            val used = remember(current, chosen, assets.fontCount, videos) {
                VideoPainter(current, chosen, assets, fonts).also { painter = it }
            }
            val drawn = Modifier.fillMaxSize().drawWithContent {
                loaded
                canvas = size
                val shown = second
                coming?.let { with(used) { paint(it) } }
                if (coming != null) {
                    // One rectangle over everything would make Skia skip what is below it
                    val half = Size(size.width, size.height / 2)
                    drawRect(Color.Black, size = half)
                    drawRect(Color.Black, Offset(0f, half.height), half)
                }
                drawContent()
                assets.closeDropped()
                onDraw(shown)
            }
            VideoFrame(used, { second }, drawn)
        }
    }

    /** Returns what is wrong with the file, or an empty text. */
    fun load(text: String, locale: String): String = try {
        project = VideoJson.decode(text)
        this.locale = locale
        ""
    } catch (e: VideoFormatException) {
        e.message.orEmpty()
    }

    /** A video used as a clip. It has to arrive before the one that uses it is loaded. */
    fun addVideo(path: String, text: String): String = try {
        assets.addVideo(path, text)
        videos++
        ""
    } catch (e: VideoFormatException) {
        "$path: ${e.message}"
    }

    fun seek(second: Double) {
        this.second = second
        assets.now = second
    }

    /**
     * The first time something is drawn takes much longer than the next ones. This draws [second]
     * where it is not seen, so that it does not stop the video later. A negative one ends it.
     */
    fun prepare(second: Double) {
        coming = second.takeIf { it >= 0 }
    }

    /**
     * The frames that second needs and are not here, as `path|width|number` lines. The width is 0
     * until the shape of the clip is known.
     */
    fun needs(second: Double): String {
        val painter = painter ?: return ""
        val frames = painter.clipsAt(second)
        measure(painter)
        return frames.map { (path, at) -> assets.frame(path, at) }.distinct()
            .filterNot { assets.need(it, second) }
            .joinToString("\n") { "${it.path}|${it.width}|${it.step}" }
    }

    /** Again when there is another video or canvas, or a clip whose shape was not known. */
    private fun measure(painter: VideoPainter) {
        val now = listOf(painter, canvas, shapes.toMap())
        if (now == measured || canvas.width == 0f) return
        measured = now
        assets.widths = painter.clipWidths(canvas, shapes::get).mapValues { (_, wide) ->
            MemoryAssets.WIDTHS.firstOrNull { it >= wide * ENOUGH } ?: MemoryAssets.WIDTHS.last()
        }
    }

    /** False when another frame would push out one that is about to be seen. */
    fun hasRoom(): Boolean = assets.hasRoom()

    fun addChanges(path: String, width: Int, steps: String) = assets.addChanges(
        path,
        width,
        steps.split(',').mapNotNull(String::toIntOrNull).toIntArray(),
    )

    /** The named parts of the app at that second, as `track|name|x,y x,y x,y x,y` lines. */
    fun zones(second: Double): String = painter?.zonesAt(second).orEmpty().joinToString("\n") {
        "${it.track}|${it.name}|" + it.corners.joinToString(" ") { (x, y) -> "$x,$y" }
    }

    fun addImage(path: String, bytes: ByteArray) = added { assets.addImage(path, bytes) }

    fun addFont(path: String, bytes: ByteArray) = added { assets.addFont(path, bytes) }

    fun addFrame(path: String, width: Int, step: Int, second: Double, bytes: ByteArray) = added {
        assets.addFrame(Frame(path, width, step), second, bytes)
    }

    /** Forgets everything read from [path], because the file changed. */
    fun forget(path: String) = added {
        assets.forget(path)
        shapes.remove(path)
    }

    /** How many times higher than wide each clip is. */
    private val shapes = HashMap<String, Float>()

    fun addShape(path: String, aspect: Double) {
        shapes[path] = aspect.toFloat()
    }

    private companion object {
        /** A picture a little smaller than its place looks the same and is a third of the work. */
        const val ENOUGH = 0.85f
    }

    private fun added(change: () -> Unit) {
        change()
        loaded++
    }
}
