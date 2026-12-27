package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.ribod.storestudio.video.model.DeviceTrack
import dev.ribod.storestudio.video.model.VideoJson
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FrameRendererTest {
    /** A screen with a red card, so its place can be found in the picture. */
    private val screen = ImageBitmap(108, 240).also { image ->
        val paint = Paint()
        val canvas = Canvas(image)
        paint.color = Color.White
        canvas.drawRect(Offset.Zero.x, 0f, 108f, 240f, paint)
        paint.color = Color.Red
        canvas.drawRect(27f, 24f, 81f, 48f, paint)
    }

    private inner class Assets(val present: Boolean = true) : VideoAssets {
        override fun image(path: String) = screen.takeIf { present }

        override fun clip(path: String, second: Double) = screen.takeIf { present }

        override fun font(path: String, weight: Int): FontFamily? = null
    }

    private fun video(tracks: String) = VideoJson.decode(
        """{"schemaVersion":1,"id":"v","size":"540x960","duration":10,"locales":["en"],"font":"f",
        "clips":{"app":{"src":"app","zones":{"card":[0.25,0.1,0.5,0.1]}}},"tracks":[$tracks]}""",
    )

    private val phone = """{"id":"p","type":"device","sway":0,
        "items":[{"id":"i","start":0,"end":10,"clip":"app"}],
        "camera":[{"id":"c","at":0,"size":0.6,"y":0.5,"yaw":%s,"focus":"card"}]}"""

    private fun ByteArray.at(x: Int, y: Int): Triple<Int, Int, Int> {
        val i = (y * 540 + x) * 4
        val (b, g, r) = (0..2).map { this[i + it].toInt() and 255 }
        return Triple(r, g, b)
    }

    private fun ByteArray.isRed(x: Int, y: Int) = at(x, y).let { (r, g, b) ->
        r > 200 && g < 60 &&
            b < 60
    }

    @Test
    fun `the focused zone is where the camera says, turned or not`() {
        for (yaw in listOf(0, 25)) {
            FrameRenderer(video(phone.format(yaw)), "en", Assets()).use { renderer ->
                val frame = renderer.pixels(1.0)
                val red = (0 until 540).filter { frame.isRed(it, 480) }
                assertTrue(abs((red.first() + red.last()) / 2 - 270) < 12, "yaw $yaw")
                val width = red.last() - red.first()
                // Half of a screen of 324 px
                assertTrue(if (yaw == 0) width in 158..164 else width < 152)
            }
        }
    }

    @Test
    fun `a matrix point is the same as a projected point`() {
        // The editor places its handles with Pose.project, the engine paints with a matrix
        val project = video(phone.format(25))
        FrameRenderer(project, "en", Assets()).use { renderer ->
            val pose = renderer.painter.timeline.pose(
                project.tracks.filterIsInstance<DeviceTrack>().single(),
                1.0,
            )
            val frame = renderer.pixels(1.0)
            val left = 270 + pose.project(-81.0, 0.0, 0.0, VIEWER * 540).first
            val right = 270 + pose.project(81.0, 0.0, 0.0, VIEWER * 540).first
            val red = (0 until 540).filter { frame.isRed(it, 480) }
            assertTrue(abs(red.first() - left) < 2.5, "$left ${red.first()}")
            assertTrue(abs(red.last() - right) < 2.5, "$right ${red.last()}")
        }
    }

    @Test
    fun `the same instant is always the same picture`() {
        val project = video(everything)
        val first = FrameRenderer(project, "en", Assets()).use { it.pixels(2.3) }
        FrameRenderer(project, "en", Assets()).use { renderer ->
            renderer.pixels(7.0)
            renderer.pixels(0.1)
            assertContentEquals(first, renderer.pixels(2.3))
            File("build/reports").mkdirs()
            File("build/reports/everything.png").writeBytes(renderer.png(2.3))
        }
    }

    @Test
    fun `missing files leave a hole and not a crash`() {
        FrameRenderer(video(everything), "en", Assets(present = false)).use { it.pixels(2.3) }
    }

    @Test
    fun `a circle closes in from the edges`() {
        val tracks = """{"id":"m","type":"media","items":[
            {"id":"a","start":0,"end":10,"color":"#0000FF"},
            {"id":"b","start":1,"end":10,"color":"#FF0000","enter":"circle","enterLength":1}]}"""
        FrameRenderer(video(tracks), "en", Assets()).use { renderer ->
            val middle = renderer.pixels(1.5)
            assertTrue(middle.isRed(2, 2) && !middle.isRed(270, 480))
            assertTrue(renderer.pixels(2.0).isRed(270, 480))
        }
    }

    @Test
    fun `a text that does not fit is reported`() {
        fun problems(text: String) = FrameRenderer(
            video(
                """{"id":"x","type":"text","items":[{"id":"t","start":0,"end":3,"text":"$text"}]}""",
            ),
            "en",
            Assets(),
        ).use { it.painter.textProblems() }
        assertEquals(emptyList(), problems("Hello"))
        assertEquals(
            listOf("t"),
            problems("A very long caption that does not fit").map {
                it.where
            },
        )
    }

    private val everything = """
        {"id":"m","type":"media","items":[{"id":"a","start":0,"end":10,"colors":["#3F7BFF","#12307E"]},
          {"id":"b","start":0,"end":10,"image":"x","box":[0.8,0.8,0.1,0.1],"drift":0.2,"enter":"fade"}]},
        {"id":"p","type":"device","beat":120,"items":[{"id":"i","start":0,"end":10,"clip":"app"}],
          "camera":[{"id":"c","at":0,"size":0.65,"yaw":-14,"pitch":5,"roll":-2,"y":0.63}]},
        {"id":"l","type":"lift","items":[{"id":"li","start":1.5,"end":4,"zone":"card","scale":1.3}]},
        {"id":"t","type":"tap","items":[{"id":"h","start":1,"end":4,"zone":[0.1,0.5,0.8,0.06]},
          {"id":"f","start":2,"end":2.5,"zone":[0.4,0.7,0.2,0.05],"style":"finger"}]},
        {"id":"x","type":"text","items":[{"id":"w","start":2,"end":4,"text":"Your day in\none small list"}]}
    """

    @Test
    fun `the status bar is black over a light screen and white over a dark one`() {
        fun bar(icons: String, color: Color): List<Triple<Int, Int, Int>> {
            val picture = ImageBitmap(108, 240).also {
                Canvas(it).drawRect(0f, 0f, 108f, 240f, Paint().apply { this.color = color })
            }
            val assets = object : VideoAssets by Assets() {
                override fun clip(path: String, second: Double) = picture
            }
            val track = """{"id":"p","type":"device","sway":0,"hole":false,
                "statusBar":{"time":null,"wifi":null,"cellular":null$icons},
                "items":[{"id":"i","start":0,"end":10,"clip":"app"}],
                "camera":[{"id":"c","at":0,"size":0.8,"y":0.5}]}"""
            val pixels = FrameRenderer(video(track), "en", assets).use { it.pixels(1.0) }
            // Right end of the bar, where the battery is
            val top = (960 - 432 * 240 / 108) / 2 + (0.035 * 432).toInt()
            return (430..458).map { pixels.at(it, top) }
        }
        assertTrue(bar("", Color.White).any { it.first < 60 })
        assertTrue(bar("", Color.Black).any { it.first > 200 })
        assertTrue(bar(""","icons":"light"""", Color.White).none { it.first < 60 })
    }

    @Test
    fun `the glass only reflects light when it is asked to`() {
        fun middle(glare: String): Int {
            val picture = ImageBitmap(108, 240).also {
                Canvas(it).drawRect(0f, 0f, 108f, 240f, Paint().apply { color = Color.Black })
            }
            val assets = object : VideoAssets by Assets() {
                override fun clip(path: String, second: Double) = picture
            }
            val track = """{"id":"p","type":"device","sway":0$glare,
                "items":[{"id":"i","start":0,"end":10,"clip":"app"}],
                "camera":[{"id":"c","at":0,"size":0.8,"y":0.5}]}"""
            val pixels = FrameRenderer(video(track), "en", assets).use { it.pixels(1.0) }
            return pixels.at(270, 480).first
        }
        assertEquals(0, middle(""))
        assertTrue(middle(""","glare":0.5""") in 10..24)
        assertTrue(middle(""","glare":1""") in 25..40)
    }

    @Test
    fun `the mark of a tap stays where the finger pressed`() {
        val moving = """{"app":{"src":"app","zones":
            {"b":[[0,0.4,0.4,0.2,0.1],[1,0.4,0.8,0.2,0.1]]}}}"""
        val still = moving.replace(",[1,0.4,0.8,0.2,0.1]", "")
        val tracks = """{"id":"p","type":"device","sway":0,"items":[
            {"id":"i","start":0,"end":10,"clip":"app"}],"camera":[{"id":"c","at":0,"y":0.5}]},
            {"id":"t","type":"tap","items":[{"id":"x","start":0.4,"end":1.4,"zone":"b",
            "style":"finger"}]}"""
        fun frame(clips: String) = VideoJson.decode(
            """{"schemaVersion":1,"id":"v","size":"540x960","duration":10,"locales":["en"],
            "clips":$clips,"tracks":[$tracks]}""",
        ).let { FrameRenderer(it, "en", Assets()).use { frame -> frame.pixels(1.15).copyOf() } }
        assertContentEquals(frame(still), frame(moving))
    }

    @Test
    fun `the height is even for every width`() {
        val wide = video(phone.format(0)).copy(size = "1920x1080")
        FrameRenderer(wide, "en", Assets(), 1080).use { assertEquals(606, it.height) }
    }

    @Test
    fun `the graphics card draws the same picture`() {
        // Skiko does not promise this way in. On a Mac it has to go on opening
        val mac = "mac" in System.getProperty("os.name").lowercase()
        if (mac && System.getenv("CI") == null) assertTrue(FrameRenderer.hasCard)
        if (!FrameRenderer.hasCard) return
        val project = video(phone.format(25))
        fun frame(fast: Boolean) =
            FrameRenderer(project, "en", Assets(), fast = fast).use { it.pixels(1.0) }
        val processor = frame(false)
        val card = frame(true)
        val far = processor.indices.sumOf {
            abs((processor[it].toInt() and 255) - (card[it].toInt() and 255))
        }
        assertTrue(far.toDouble() / processor.size < 1.0, "$far")
    }

    @Test
    fun `two shadows of the same size keep their own corners`() {
        val shadows = Shadows()
        fun drawn(shadows: Shadows, radius: Float): IntArray {
            val image = ImageBitmap(100, 100)
            CanvasDrawScope().draw(
                Density(1f),
                LayoutDirection.Ltr,
                Canvas(image),
                Size(100f, 100f),
            ) { with(shadows) { shadow(Rect(20f, 20f, 80f, 80f), radius, 10f, 0f, 1f) } }
            return IntArray(100 * 100).also { image.readPixels(it) }
        }
        drawn(shadows, 0f)
        assertContentEquals(drawn(Shadows(), 30f), drawn(shadows, 30f))
    }
}
