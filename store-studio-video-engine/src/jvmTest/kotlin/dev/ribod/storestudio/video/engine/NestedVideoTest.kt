package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.createFontFamilyResolver
import dev.ribod.storestudio.video.model.VideoJson
import dev.ribod.storestudio.video.model.VideoProject
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals

class NestedVideoTest {
    private fun video(tracks: String, clips: String = "") = VideoJson.decode(
        """{"schemaVersion":1,"id":"v","size":"270x480","duration":4,"locales":["en"],
        "clips":{$clips},"tracks":[$tracks]}""",
    )

    private val ending = """{"id":"b","type":"media","items":[
        {"id":"f","start":0,"end":4,"colors":["#3F7BFF","#0E1626"],"motion":"folds"}]},
        {"id":"s","type":"shape","viewport":[100,100],"camera":[{"id":"c","at":0,"size":0.8}],
        "items":[{"id":"p","start":1,"end":4,"path":"M20,20H80V80H20Z","enter":"grow"}]},
        {"id":"e","type":"effect","items":[
        {"id":"k","start":1,"end":3,"style":"confetti","colors":["#FF0000"]},
        {"id":"r","start":1,"end":3,"style":"rings","colors":["#00FF00"]}]}"""

    private fun assets(vararg videos: Pair<String, VideoProject>) = object : VideoAssets {
        override fun image(path: String): ImageBitmap? = null

        override fun clip(path: String, second: Double): ImageBitmap? = null

        override fun font(path: String, weight: Int): FontFamily? = null

        override fun video(path: String) = videos.toMap()[path]
    }

    private fun frame(project: VideoProject, assets: VideoAssets, second: Double) =
        FrameRenderer(project, "en", assets).use { it.pixels(second) }

    private val clip = """"end":{"src":"e.video.json"}"""

    private fun using(start: Double, end: Double, from: Double = 0.0) = video(
        """{"id":"m","type":"media","items":[
        {"id":"i","start":$start,"end":$end,"clip":"end","from":$from}]}""",
        clip,
    )

    @Test
    fun `a video inside another is the same picture at its own time`() {
        val inside = video(ending)
        val files = assets("e.video.json" to inside)
        for (second in listOf(0.0, 1.1, 1.5, 2.6)) {
            assertContentEquals(
                frame(inside, files, second),
                frame(using(1.0, 4.0), files, second + 1),
            )
        }
        val late = frame(using(0.0, 4.0, from = 9.0), files, 1.0)
        assertContentEquals(frame(inside, files, 4 - 1.0 / 60), late)
    }

    @Test
    fun `folds shapes and confetti move and repeat exactly`() {
        val project = video(ending)
        val first = frame(project, assets(), 1.5)
        assertContentEquals(first, frame(project, assets(), 1.5))
        assertFalse(first.contentEquals(frame(project, assets(), 1.6)))
        // The square covers the middle once it has grown
        val middle = (240 * 270 + 135) * 4
        assertEquals(-1, frame(project, assets(), 3.5)[middle].toInt())
        assertNotEquals(-1, frame(project, assets(), 0.5)[middle].toInt())
    }

    @Test
    fun `a video inside itself does not hang`() {
        val loop = using(0.0, 4.0)
        frame(loop, assets("e.video.json" to loop), 1.0)
    }

    @Test
    fun `a path that cannot be read is reported and not drawn`() {
        val project = video(
            """{"id":"s","type":"shape","viewport":[10,10],"items":[
            {"id":"bad","start":0,"end":4,"path":"nonsense"}]}""",
        )
        FrameRenderer(project, "en", assets()).use {
            it.pixels(1.0)
            assertEquals(listOf("bad"), it.painter.textProblems().map { problem -> problem.where })
        }
    }

    @Test
    fun `says how wide each clip is seen at most, also inside another video`() {
        val inner = video(
            """{"id":"m","type":"media","items":[
            {"id":"a","start":0,"end":4,"clip":"small","box":[0,0,0.5,0.1]},
            {"id":"b","start":0,"end":4,"clip":"cover"},
            {"id":"c","start":0,"end":4,"clip":"unknown"}]}""",
            """"small":{"src":"small.mov"},"cover":{"src":"cover.mov"},"unknown":{"src":"x.mov"}""",
        )
        val outer = video(
            """{"id":"m","type":"media","items":[{"id":"i","start":0,"end":4,"clip":"end"}]},
            {"id":"d","type":"device","sway":0,"items":[{"id":"s","start":0,"end":4,"clip":"app"}],
            "camera":[{"id":"k","at":0,"size":0.5},{"id":"z","at":2,"size":2,"ease":"linear"}]}""",
            """$clip,"app":{"src":"app.mov"}""",
        )
        val painter =
            VideoPainter(outer, "en", assets("e.video.json" to inner), createFontFamilyResolver())
        // A picture twice as wide as it is high has to be wider to cover a canvas standing up
        val aspects = mapOf("small.mov" to 0.1f, "cover.mov" to 0.5f, "app.mov" to 2f)
        val widths = painter.clipWidths(Size(100f, 200f), aspects::get)
        assertEquals(setOf("small.mov", "cover.mov", "app.mov"), widths.keys)
        assertEquals(200f, widths.getValue("small.mov"), 0.1f)
        assertEquals(400f, widths.getValue("cover.mov"), 0.1f)
        assertEquals(200f, widths.getValue("app.mov"), 0.1f)
    }
}
