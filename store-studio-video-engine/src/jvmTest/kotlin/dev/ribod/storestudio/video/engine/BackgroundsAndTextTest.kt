package dev.ribod.storestudio.video.engine

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontFamily
import dev.ribod.storestudio.video.model.MediaMotion
import dev.ribod.storestudio.video.model.VideoJson
import java.awt.Font
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import java.awt.Color as AwtColor

class BackgroundsAndTextTest {

    private val noAssets = object : VideoAssets {
        override fun image(path: String): ImageBitmap? = null
        override fun clip(path: String, second: Double): ImageBitmap? = null
        override fun font(path: String, weight: Int): FontFamily? = null
    }

    private val motions = listOf(
        MediaMotion.WAVES,
        MediaMotion.AURORA,
        MediaMotion.DOTS,
        MediaMotion.GRID,
        MediaMotion.STARS,
        MediaMotion.BUBBLES,
        MediaMotion.RAYS,
    )

    private fun motionName(motion: MediaMotion) = motion.name.lowercase()

    private fun bgProject(
        motion: MediaMotion,
        size: String = "360x640",
        box: String? = null,
        colors: String = """["#6D4AFF","#23C4F8","#FF6B9A"]""",
        alpha: Double = 1.0,
    ): String {
        val boxJson = if (box != null) ""","box":$box""" else ""
        val greenBg = if (box != null) {
            """{"id":"g","start":0,"end":10,"color":"#00FF00"},"""
        } else {
            ""
        }
        return """{"schemaVersion":1,"id":"bg-${motion.name}","size":"$size","duration":10,
            "locales":["en"],"font":"f","tracks":[{"id":"m","type":"media","items":[
            $greenBg
            {"id":"b","start":0,"end":10,"colors":$colors,"motion":"${motionName(motion)}",
            "opacity":$alpha$boxJson}]}]}"""
    }

    private fun textProject(itemJson: String, size: String = "540x960") = VideoJson.decode(
        """{"schemaVersion":1,"id":"tx","size":"$size","duration":5,"locales":["en"],"font":"f",
        "tracks":[
            {"id":"m","type":"media","items":[{"id":"bg","start":0,"end":5,"color":"#121528"}]},
            {"id":"t","type":"text","items":[$itemJson]}
        ]}""",
    )

    @Test
    fun aShaderPaintsWithItsSizeTimeAndColors() {
        val code = "half4 main(float2 p) { return p.x < size.x * time ? color1 : color2; }"
        val project = VideoJson.decode(
            """{"schemaVersion":1,"id":"s","size":"40x40","duration":1,"locales":["en"],"tracks":[
            {"id":"m","type":"media","items":[{"id":"a","start":0,"end":1,"shader":"$code",
            "colors":["#FF0000","#0000FF"]}]}]}""",
        )
        FrameRenderer(project, "en", noAssets, 40).use { renderer ->
            val pixels = renderer.pixels(0.5)
            fun bgra(x: Int) = List(4) { pixels[(20 * 40 + x) * 4 + it].toInt() and 255 }
            assertEquals(listOf(0, 0, 255, 255), bgra(10))
            assertEquals(listOf(255, 0, 0, 255), bgra(30))
        }
    }

    private fun diffRatio(a: ByteArray, b: ByteArray): Double {
        var diff = 0
        val pixels = a.size / 4
        for (i in 0 until pixels) {
            val o = i * 4
            if (abs((a[o].toInt() and 255) - (b[o].toInt() and 255)) > 2 ||
                abs((a[o + 1].toInt() and 255) - (b[o + 1].toInt() and 255)) > 2 ||
                abs((a[o + 2].toInt() and 255) - (b[o + 2].toInt() and 255)) > 2
            ) {
                diff++
            }
        }
        return diff.toDouble() / pixels
    }

    @Test
    fun `each background paints, moves, is deterministic, and clips to target`() {
        for (motion in motions) {
            val proj = VideoJson.decode(bgProject(motion))
            val first = FrameRenderer(proj, "en", noAssets).use { it.pixels(1.5) }
            val other = FrameRenderer(proj, "en", noAssets).use { it.pixels(4.7) }
            assertFalse(first.all { it == 0.toByte() }, "$motion should paint")
            assertTrue(diffRatio(first, other) > 0.02, "$motion should move between frames")
            FrameRenderer(proj, "en", noAssets).use { r ->
                r.pixels(7.1)
                assertContentEquals(first, r.pixels(1.5), "$motion must be deterministic")
            }

            // Clipping check against solid green base.
            val clipped = VideoJson.decode(bgProject(motion, box = "[0.2,0.2,0.6,0.5]"))
            val px = FrameRenderer(clipped, "en", noAssets).use { it.pixels(2.0) }
            // Pixel at (10, 10) is outside box -> must remain pure green (BGR: 0, 255, 0).
            val idx = (10 * 360 + 10) * 4
            assertTrue(
                (px[idx].toInt() and 255) < 10 &&
                    (px[idx + 1].toInt() and 255) > 245 &&
                    (px[idx + 2].toInt() and 255) < 10,
                "$motion painted outside target box",
            )
        }
    }

    @Test
    fun `a gradient goes from the first letter to the last one, however it enters`() {
        for (enter in listOf("cut", "type", "letters", "zoom", "word-rise")) {
            val project = textProject(
                """{"id":"t","start":0,"end":4,"text":"MMM MMM","y":0.5,"size":0.15,"shadow":false,
                "colors":["#FF0000","#0000FF"],"enter":"$enter","exit":"cut"}""",
            )
            val pixels = FrameRenderer(project, "en", noAssets).use { it.pixels(3.0) }

            // The average of blue less red, on each half of what is not the background
            fun tone(half: IntRange) =
                half.flatMap { x -> (440..520).map { y -> (y * 540 + x) * 4 } }
                    .map { (pixels[it].toInt() and 255) - (pixels[it + 2].toInt() and 255) }
                    .filter { abs(it) > 60 }.average()
            assertTrue(tone(0..200) < -80, "$enter starts red")
            assertTrue(tone(340..539) > 80, "$enter ends blue")
        }
    }

    @Test
    fun `countTextNumbers preserves symbols, decimals and separators`() {
        assertEquals("Saved \$0.00 today", countTextNumbers("Saved \$1,234.50 today", 0.0))
        assertEquals("Saved \$1,234.50 today", countTextNumbers("Saved \$1,234.50 today", 1.0))
        assertEquals("€49,75 left", countTextNumbers("€99,50 left", 0.5))
        assertEquals("Up 21%", countTextNumbers("Up 42%", 0.5))
        assertEquals("1,000 items", countTextNumbers("2,000 items", 0.5))
    }

    @Test
    fun `each text enter settles cleanly into the same picture as cut`() {
        val cutProj = textProject(
            """{"id":"t1","start":0,"end":4,"text":{"en":"Hello Demo"},"y":0.5,"size":0.09,
            "enter":"cut","exit":"cut"}""",
        )
        val cutPx = FrameRenderer(cutProj, "en", noAssets).use { it.pixels(2.5) }
        for (enter in listOf("type", "zoom", "slide", "fade", "rise", "word-rise")) {
            val p = textProject(
                """{"id":"t1","start":0,"end":4,"text":{"en":"Hello Demo"},"y":0.5,"size":0.09,
                "enter":"$enter","exit":"cut"}""",
            )
            val px = FrameRenderer(p, "en", noAssets).use { it.pixels(2.5) }
            val diff = diffRatio(cutPx, px)
            assertTrue(diff < 0.002, "enter=$enter diff vs cut was $diff")
        }
        // Letters are drawn per glyph, so allow slight kerning variance vs whole-word cut.
        val lettersProj = textProject(
            """{"id":"t1","start":0,"end":4,"text":{"en":"Hello Demo"},"y":0.5,"size":0.09,
            "enter":"letters","exit":"cut"}""",
        )
        val lettersPx = FrameRenderer(lettersProj, "en", noAssets).use { it.pixels(2.5) }
        assertTrue(diffRatio(cutPx, lettersPx) < 0.04)
    }

    @Test
    fun `wrapped text updates textBoxes accurately`() {
        val unwrapped = textProject(
            """{"id":"t1","start":0,"end":4,"text":{"en":"One two three four five six"},
            "size":0.08,"enter":"cut"}""",
        )
        val wrapped = textProject(
            """{"id":"t1","start":0,"end":4,"text":{"en":"One two three four five six"},
            "size":0.08,"width":0.5,"enter":"cut"}""",
        )
        val b1 = FrameRenderer(unwrapped, "en", noAssets).use {
            it.painter.textBoxes().getValue("t1")
        }
        val b2 = FrameRenderer(wrapped, "en", noAssets).use {
            it.painter.textBoxes().getValue("t1")
        }
        assertTrue(b2.width < b1.width, "wrapped width should shrink")
        assertTrue(b2.height > b1.height, "wrapped height should grow")
    }
}
