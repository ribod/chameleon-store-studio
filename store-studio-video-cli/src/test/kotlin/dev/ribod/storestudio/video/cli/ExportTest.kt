package dev.ribod.storestudio.video.cli

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.math.abs

class ExportTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val videos by lazy { VideoFolder(temporary.newFolder("app", "videos")) }

    private fun ffmpeg(vararg args: String) =
        Ffmpeg.run(listOf(Ffmpeg.ffmpeg, "-v", "error", "-y") + args)

    /** Red for a second, then green from 1 to 4 written as one single frame, then blue. */
    private fun recording(): File {
        val out = File(videos.root, "assets").apply { mkdirs() }.resolve("screen.mp4")
        ffmpeg(
            "-f", "lavfi", "-i", "color=red:s=90x200:r=30:d=1",
            "-f", "lavfi", "-i", "color=green:s=90x200:r=30:d=0.03",
            "-f", "lavfi", "-i", "color=blue:s=90x200:r=30:d=1",
            "-filter_complex",
            "[1:v]setpts=PTS+1/TB[g];[2:v]setpts=PTS+4/TB[b];" +
                "[0:v][g]interleave[rg];[rg][b]interleave[v]",
            "-map", "[v]", "-fps_mode", "vfr", "-c:v", Ffmpeg.videoEncoder, "-b:v", "1M", out.path,
        )
        return out
    }

    private fun ClipReader.colorAt(second: Double): String {
        val image = frame(second)!!
        val pixel = IntArray(1).also { image.readPixels(it, 45, 100, 1, 1) }[0]
        val (r, g, b) = listOf(16, 8, 0).map { pixel shr it and 255 }
        return if (r > g && r > b) {
            "red"
        } else if (g > b) {
            "green"
        } else {
            "blue"
        }
    }

    @Test
    fun `a recording that only stores changes shows the last frame before each time`() {
        val file = recording()
        ClipReader(file, 60).use { reader ->
            val expected = listOf(
                0.0 to "red",
                0.9 to "red",
                1.2 to "green",
                3.9 to "green",
                4.2 to "blue",
            )
            expected.forEach { (second, color) ->
                assertEquals("at $second", color, reader.colorAt(second))
            }
            // Straight into the still part, and past the end
            assertEquals("green", reader.colorAt(3.0))
            assertEquals("blue", reader.colorAt(60.0))
            assertEquals("red", reader.colorAt(0.2))
        }
    }

    private fun project(): String {
        recording()
        ffmpeg("-f", "lavfi", "-i", "sine=440:d=6", File(videos.root, "assets/song.wav").path)
        videos.file("demo").writeText(
            """
            {"schemaVersion":1,"id":"demo","size":"270x480","fps":30,"duration":4,"locales":["es","en"],
             "clips":{"app":{"src":"assets/screen.mp4","marks":{"blue":4}}},
             "tracks":[
              {"id":"back","type":"media","items":[{"id":"white","start":0,"end":4,"color":"#FFFFFF"}]},
              {"id":"phone","type":"device","sway":0,"camera":[{"id":"c","at":0,"y":0.5}],"items":[
                {"id":"one","start":0,"end":2,"clip":"app"},
                {"id":"two","start":2,"end":4,"clip":"app","from":"blue"}]},
              {"id":"music","type":"audio","items":[
                {"id":"song","start":1,"end":3,"src":"assets/song.wav","volume":0.5}]}]}
            """.trimIndent(),
        )
        return "demo"
    }

    private fun level(file: File, from: Double, length: Double): Double {
        val log = temporary.newFile()
        ProcessBuilder(
            Ffmpeg.ffmpeg, "-nostdin", "-ss", "$from", "-t", "$length", "-i", file.path,
            "-vn", "-af", "volumedetect", "-f", "null", "-",
        ).redirectError(log).start().waitFor()
        return Regex("mean_volume: (\\S+) dB").find(log.readText())!!.groupValues[1].toDouble()
    }

    @Test
    fun `an exported video has its size, length, pictures and sound in place`() {
        val project = videos.load(project())
        val out = File(videos.build, "demo-es.mp4")
        var last = 0
        Exporter(videos, project).export("es", out) { done, total ->
            assertEquals(120, total)
            last = done
        }
        assertEquals(120, last)
        val info = Ffmpeg.probe(out)
        assertEquals(270 to 480, info.width to info.height)
        assertEquals("30/1", info.frameRate)
        assertTrue("${info.duration}", abs(info.duration - 4) < 0.05)
        assertTrue("silent before the song", level(out, 0.0, 0.8) < -60)
        assertTrue("the song", level(out, 1.2, 1.5) > -40)
        assertTrue("silent after the song", level(out, 3.2, 0.7) < -60)

        fun middle(second: Double): List<Int> {
            val png = temporary.root.resolve("f$second.png")
            ffmpeg("-ss", "$second", "-i", out.path, "-frames:v", "1", png.path)
            val color = Bitmap.makeFromImage(
                Image.makeFromEncoded(png.readBytes()),
            ).getColor(135, 240)
            return listOf(16, 8, 0).map { color shr it and 255 }
        }
        assertTrue(middle(0.5).let { (r, g, b) -> r > 180 && g < 80 && b < 80 })
        assertTrue(middle(1.5).let { (r, g, _) -> g > r })
        assertTrue(middle(2.5).let { (r, _, b) -> b > 180 && r < 80 })
        assertTrue(videos.build.listFiles()!!.none { it.name.startsWith(".") })
    }

    @Test
    fun `a missing file stops the export with its name`() {
        val project = videos.load(project())
        File(videos.root, "assets/song.wav").delete()
        val out = File(videos.build, "demo-es.mp4")
        val error = assertThrows(VideoException::class.java) {
            Exporter(videos, project).export("es", out)
        }
        assertTrue(error.message!!, "assets/song.wav" in error.message!!)
        assertFalse(out.exists())
    }

    @Test
    fun `a program that hangs is stopped`() {
        val started = System.nanoTime()
        assertThrows(VideoException::class.java) { runProgram(ProcessBuilder("sleep", "20"), 1) }
        assertTrue(System.nanoTime() - started < 10_000_000_000)
        assertEquals(0 to "hello\n", runProgram(ProcessBuilder("echo", "hello"), 10))
    }

    @Test
    fun `the silence after the sounds has an end`() {
        // ffmpeg 8.1 sometimes goes on writing for ever when only atrim says where to stop
        assertTrue("apad=whole_dur=3.500000," in Exporter.mix(listOf("anull"), 3.5))
    }
}
