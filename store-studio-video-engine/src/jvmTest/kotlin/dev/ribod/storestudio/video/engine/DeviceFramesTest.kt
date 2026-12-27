package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.text.font.FontFamily
import dev.ribod.storestudio.video.model.DeviceFrame
import dev.ribod.storestudio.video.model.DeviceTrack
import dev.ribod.storestudio.video.model.LiftItem
import dev.ribod.storestudio.video.model.LiftTrack
import dev.ribod.storestudio.video.model.VideoJson
import dev.ribod.storestudio.video.model.ZoneRef
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import dev.ribod.storestudio.video.model.Rect as Zone

class DeviceFramesTest {
    private val shapes = mapOf(
        "phone" to (411 to 914),
        "iphone" to (440 to 956),
        "tablet" to (1280 to 800),
        "ipad" to (1024 to 1366),
        "laptop" to (1280 to 800),
        "window" to (1280 to 800),
        "browser" to (1280 to 800),
        "tablet-7" to (600 to 960),
        "watch" to (227 to 227),
        "watch-square" to (205 to 251),
        "tv" to (960 to 540),
        "car" to (1024 to 600),
        "xr" to (1024 to 640),
        "none" to (411 to 914),
    )

    /** A blue screen of the shape of each device; its clip is called like the device. */
    private val assets = object : VideoAssets {
        override fun image(path: String): ImageBitmap? = null

        override fun font(path: String, weight: Int): FontFamily? = null

        override fun clip(path: String, second: Double): ImageBitmap {
            val (w, h) = shapes.getValue(path.removeSuffix("-lying"))
                .let { (w, h) -> if (path.endsWith("-lying")) h to w else w to h }
            return ImageBitmap(w, h).also { image ->
                val blue = Paint().apply { color = Color.Blue }
                Canvas(image).drawRect(Rect(0f, 0f, w.toFloat(), h.toFloat()), blue)
            }
        }
    }

    private fun video(frame: String, clip: String = frame, size: Double) = VideoJson.decode(
        """{"schemaVersion":1,"id":"v","size":"960x960","duration":2,"locales":["en"],
        "clips":{"c":{"src":"$clip"}},"tracks":[
        {"id":"b","type":"media","items":[{"id":"w","start":0,"end":2,"color":"#FFFFFF"}]},
        {"id":"d","type":"device","sway":0,"frame":"$frame","statusBar":{"time":"9:41"},
         "items":[{"id":"i","start":0,"end":2,"clip":"c"}],
         "camera":[{"id":"k","at":0,"size":$size,"y":0.5}]}]}""",
    )

    private fun ByteArray.blue(x: Int, y: Int) = ((y * 960 + x) * 4).let {
        this[it].toInt() and 255 > 200 && this[it + 1].toInt() and 255 < 90
    }

    @Test
    fun `every frame leaves its screen whole and in the middle`() {
        val folder = File("build/reports/frames").apply { mkdirs() }
        for ((frame, shape) in shapes) {
            val (w, h) = shape
            val size = if (w > h) 0.75 else 0.35
            FrameRenderer(video(frame, size = size), "en", assets).use { renderer ->
                File(folder, "$frame.png").writeBytes(renderer.png(1.0))
                val picture = renderer.pixels(1.0)
                // Away from the status bar, the camera and the corners
                val away = if (frame == "watch") 0.02 else 0.3
                val row = 480 + (size * 960 * h / w * away).toInt()
                val seen = (0 until 960).filter { picture.blue(it, row) }
                assertEquals(size * 960, seen.size.toDouble(), 6.0, frame)
                assertEquals(480.0, (seen.first() + seen.last()) / 2.0, 2.0, frame)
            }
        }
    }

    @Test
    fun `the camera follows the edge of a phone that lies down`() {
        FrameRenderer(video("iphone", "iphone-lying", 0.8), "en", assets).use { renderer ->
            File("build/reports/frames").mkdirs()
            File("build/reports/frames/iphone-lying.png").writeBytes(renderer.png(1.0))
            val picture = renderer.pixels(1.0)
            val dp = 0.8 * 960 / 956
            assertEquals(false, picture.blue((96 + 29 * dp).toInt(), 480))
            assertEquals(true, picture.blue(480, (480 - 440 * dp / 2 + 29 * dp).toInt()))
        }
    }

    @Test
    fun `a lifted piece goes to the middle of a phone but stays in its pane of a laptop`() {
        for ((frame, moves) in listOf("phone" to true, "laptop" to false)) {
            val still = video(frame, size = 0.5)
            val item = LiftItem("u", 0.0, 2.0, ZoneRef.Fixed(Zone(0.6, 0.4, 0.3, 0.1)))
            val lifted = still.copy(tracks = still.tracks + LiftTrack("l", listOf(item)))
            val before = FrameRenderer(still, "en", assets).use { it.pixels(1.0) }
            val after = FrameRenderer(lifted, "en", assets).use { it.pixels(1.0) }
            // Its shadow is what changes around it
            val changed = (0 until 960 * 960).filter { before[it * 4] != after[it * 4] }
            val middle = changed.map { it % 960 }.average()
            // The middle of the piece is a quarter of the screen to the right
            assertEquals(if (moves) 480.0 else 600.0, middle, 12.0, frame)
        }
    }

    @Test
    fun `without a frame the clip says which device it is`() {
        val auto = video("auto", "ipad", 0.4)
        val clips = auto.clips.mapValues { it.value.copy(device = DeviceFrame.IPAD) }
        val drawn = FrameRenderer(auto.copy(clips = clips), "en", assets).use { it.pixels(1.0) }
        val said = FrameRenderer(video("ipad", "ipad", 0.4), "en", assets).use { it.pixels(1.0) }
        assertContentEquals(said, drawn)
    }

    @Test
    fun `with fit every device is whole and as large as it may be`() {
        val folder = File("build/reports/frames").apply { mkdirs() }
        for (frame in shapes.keys) {
            val video = video(frame, size = 1.0)
            val track = video.tracks.filterIsInstance<DeviceTrack>().single()
            val fitted = video.copy(tracks = listOf(video.tracks[0], track.copy(fit = 0.9)))
            FrameRenderer(fitted, "en", assets).use { renderer ->
                File(folder, "$frame-fit.png").writeBytes(renderer.png(1.0))
                val picture = renderer.pixels(1.0)
                val rows = (0 until 960).filter { picture.blue(480, it) }
                val columns = (0 until 960).filter { picture.blue(it, 560) }
                val largest = maxOf(rows.last() - rows.first(), columns.last() - columns.first())
                // The frame takes the rest, and the base of a laptop is wider than its screen
                assertTrue(largest in 700..866, "$frame: $largest")
            }
        }
    }
}
