package dev.ribod.storestudio.video.cli

import androidx.compose.ui.graphics.toPixelMap
import dev.ribod.storestudio.video.engine.FrameRenderer
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.image.BufferedImage
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import kotlin.math.abs

/** A video that leaves its project: for another project, or in pieces for another editor. */
class TakingAwayTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private fun run(folder: VideoFolder, name: String, vararg values: Pair<String, String>) =
        OPERATIONS.single { it.name == name }.let { operation ->
            val args = Args.of(operation, values.associate { (k, v) -> k to JsonPrimitive(v) })
            operation.run(folder, args).text
        }

    private fun app(): VideoFolder {
        val module = temporary.newFolder("first", "app")
        File(module.parentFile, "settings.gradle.kts").writeText("")
        File(module, "build.gradle.kts").writeText("")
        fun res(folder: String, title: String) = File(module, "src/main/res/$folder")
            .apply { mkdirs() }.resolve("strings.xml")
            .writeText("""<resources><string name="title">$title</string></resources>""")
        res("values", "Hello")
        res("values-es", "Hola")
        val logo = File(module, "src/main/res/drawable/logo.png").apply { parentFile.mkdirs() }
        ImageIO.write(BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", logo)
        val videos = File(module, "videos").apply { mkdirs() }
        File(videos, "promo.video.json").writeText(
            """
            { "schemaVersion": 1, "id": "promo", "size": "64x64", "fps": 10, "duration": 1,
              "locales": ["en-US", "es-419"], "clips": { "end": { "src": "end.video.json" } },
              "tracks": [
                { "id": "back", "type": "media", "items": [
                  { "id": "color", "start": 0, "end": 1, "color": "#204060" },
                  { "id": "logo", "start": 0, "end": 1, "image": "@drawable/logo",
                    "box": [0, 0, 0.5, 0.5] }] },
                { "id": "over", "type": "media", "items": [
                  { "id": "half", "start": 0, "end": 1, "color": "#FF8000", "opacity": 0.5,
                    "box": [0.25, 0.25, 0.5, 0.5] },
                  { "id": "last", "start": 0.5, "end": 1, "clip": "end",
                    "box": [0.5, 0.5, 0.5, 0.5] }] },
                { "id": "tune", "type": "notes", "items": [
                  { "id": "note", "start": 0, "end": 1, "notes": ["0 A4 1 0.8"] }] }] }
            """.trimIndent(),
        )
        File(videos, "end.video.json").writeText(
            """
            { "schemaVersion": 1, "id": "end", "size": "64x64", "fps": 10, "duration": 1,
              "locales": ["en-US"], "tracks": [{ "id": "end-back", "type": "media", "items": [
                { "id": "end-color", "start": 0, "end": 1, "color": "#00FF00" }] }] }
            """.trimIndent(),
        )
        return VideoFolder(videos)
    }

    private fun picture(folder: VideoFolder, second: Double): ByteArray {
        val project = folder.load("promo")
        return FileAssets(folder, project).use { assets ->
            FrameRenderer(project, "es-419", assets, 64).use { it.pixels(second).copyOf() }
        }
    }

    @Test
    fun `a packed video looks the same in a project without the app`() {
        val first = app()
        val pack = File(first.build, "promo.video.zip")
        run(first, "pack", "video" to "promo")
        assertFalse("@drawable" in File(first.build, "promo.video.zip").readText())

        val other = VideoFolder(temporary.newFolder("second", "videos"))
        run(other, "unpack", "file" to pack.path)
        assertEquals(listOf("end", "promo"), other.ids())
        assertArrayEquals(picture(first, 0.7), picture(other, 0.7))

        // Again is fine, over other work is not
        run(other, "unpack", "file" to pack.path)
        File(other.root, "end.video.json").appendText(" ")
        assertThrows(VideoException::class.java) { run(other, "unpack", "file" to pack.path) }
        run(other, "unpack", "file" to pack.path, "replace" to "yes")
        assertFalse(File(other.root, "end.video.json").readText().endsWith(" "))
    }

    @Test
    fun `a pack cannot write outside the folder`() {
        val evil = temporary.newFile("evil.video.zip")
        ZipOutputStream(evil.outputStream()).use {
            it.putNextEntry(ZipEntry("a.video.json"))
            it.putNextEntry(ZipEntry("../../outside.txt"))
        }
        val folder = VideoFolder(temporary.newFolder("third", "videos"))
        assertThrows(VideoException::class.java) { run(folder, "unpack", "file" to evil.path) }
        assertTrue(folder.ids().isEmpty())
        assertFalse(File(temporary.root, "outside.txt").exists())
    }

    @Test
    fun `the pieces one over another are the whole video`() {
        val folder = app()
        val out = temporary.newFolder("out")
        val files = run(
            folder,
            "render",
            "video" to "promo",
            "locale" to "es-419",
            "layers" to "yes",
            "out" to out.path,
        ).lines().map(::File)
        assertEquals(
            listOf("promo-es-419.mp4", "01-back.mov", "02-over.mov", "sound-tune.wav"),
            files.map { it.name },
        )
        files.drop(1).forEach { assertEquals(it.name, 1.0, Ffmpeg.probe(it).duration, 0.01) }

        // Half transparent orange, multiplied as Compose wants it, when it comes back as a clip
        ClipReader(files[2], 10).use { reader ->
            val pixel = reader.frame(0.7)!!.toPixelMap()[20, 40]
            assertEquals("$pixel", 0.5f, pixel.alpha, 0.02f)
            assertEquals("$pixel", 1f, pixel.red, 0.03f)
            assertEquals("$pixel", 0.5f, pixel.green, 0.03f)
        }

        val joined = File(out, "joined.raw")
        Ffmpeg.run(
            listOf(
                Ffmpeg.ffmpeg, "-v", "error", "-y", "-i", files[1].path, "-i", files[2].path,
                "-filter_complex", "[0:v][1:v]overlay=format=rgb,format=bgra", "-ss", "0.7",
                "-frames:v", "1", "-f", "rawvideo", joined.path,
            ),
        )
        val whole = picture(folder, 0.7)
        val mean = joined.readBytes().zip(whole.toList()).sumOf { (a, b) ->
            abs((a.toInt() and 255) - (b.toInt() and 255))
        } / whole.size.toDouble()
        assertTrue("$mean", mean < 1)

        val part = run(
            folder,
            "render",
            "video" to "promo",
            "locale" to "es-419",
            "layers" to "yes",
            "from" to "0.5",
            "to" to "0.7",
            "out" to out.path,
        ).lines().map(::File)
        part.filter { it.extension != "srt" }.forEach {
            assertEquals(it.name, 0.2, Ffmpeg.probe(it).duration, 0.02)
        }
    }

    private fun evil(vararg files: Pair<String, ByteArray>) =
        File.createTempFile("evil", ".video.zip", temporary.root).also { file ->
            ZipOutputStream(file.outputStream()).use { zip ->
                files.forEach { (name, bytes) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(bytes)
                }
            }
        }

    @Test
    fun `a pack cannot write in the app`() {
        val folder = app()
        val target = "app/src/main/res/drawable/new.png"
        val pack = evil("a.video.json" to ByteArray(0), "resource:$target" to ByteArray(1))
        assertThrows(VideoException::class.java) { run(folder, "unpack", "file" to pack.path) }
        assertFalse(File(folder.root.parentFile.parentFile, target).exists())
        assertFalse("a" in folder.ids())
    }

    @Test
    fun `a pack that cannot be opened whole changes nothing`() {
        val folder = app()
        val before = File(folder.root, "promo.video.json").readText()
        val pack = evil("promo.video.json" to ByteArray(8), "assets/big.bin" to ByteArray(5000))
        assertThrows(VideoException::class.java) {
            unpack(folder, pack, replace = true, most = 4000)
        }
        assertEquals(before, File(folder.root, "promo.video.json").readText())
        assertTrue(folder.build.listFiles().orEmpty().none { it.name.startsWith("unpack") })
    }
}
