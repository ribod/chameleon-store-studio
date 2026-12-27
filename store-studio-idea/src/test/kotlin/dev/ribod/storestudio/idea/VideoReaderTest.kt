package dev.ribod.storestudio.idea

import dev.ribod.storestudio.idea.io.VideoReader
import dev.ribod.storestudio.idea.model.VideoState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class VideoReaderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val module by lazy { tempFolder.newFolder("app") }

    private fun write(path: String, text: String = "x", modified: Long = 1_000_000): File =
        File(module, path).apply {
            parentFile.mkdirs()
            writeText(text)
            setLastModified(modified)
        }

    private val promo = """
        {"schemaVersion":1,"id":"promo","size":"1080x1920","duration":8.5,
         "locales":["es-419","en-US"],"formats":{"wide":{"size":"1920x1080"}}}
    """.trimIndent()

    private fun load() = VideoReader.loadModule(":app", module)

    @Test
    fun testNamesOfTheFilesOfEveryFormatAndLocale() {
        write("videos/promo.video.json", promo)

        val video = load().single()

        assertNull(video.problem)
        assertEquals("1080x1920", video.size)
        assertEquals(8.5, video.duration, 0.0)
        assertEquals(listOf("es-419", "en-US"), video.locales)
        assertEquals(listOf("wide"), video.formats)
        assertEquals(
            listOf(
                "promo-es-419.mp4",
                "promo-en-US.mp4",
                "promo-wide-es-419.mp4",
                "promo-wide-en-US.mp4",
            ),
            video.files.map { it.file.name },
        )
        assertEquals(File(module, "build/store/videos"), video.files.first().file.parentFile)
        assertEquals(setOf(VideoState.NOT_EXPORTED), video.files.map { it.state }.toSet())
    }

    @Test
    fun testOutOfDateWhenTheJsonAnAssetOrAClipIsNewer() {
        val json = write("videos/promo.video.json", promo)
        write("build/store/videos/promo-es-419.mp4", modified = 2_000_000)
        fun state() = load().single().files.first().state

        assertEquals(VideoState.EXPORTED, state())

        json.setLastModified(3_000_000)
        assertEquals(VideoState.OUT_OF_DATE, state())
        json.setLastModified(1_000_000)

        val asset = write("videos/assets/fonts/inter.ttf", modified = 3_000_000)
        assertEquals(VideoState.OUT_OF_DATE, state())
        asset.delete()

        write("videos/clips/app-es.mov", modified = 3_000_000)
        assertEquals(VideoState.OUT_OF_DATE, state())
    }

    @Test
    fun testBrokenFilesGetARowWithTheProblem() {
        write("videos/a.video.json", "{\"id\":")
        write("videos/b.video.json", "[1]")
        write("videos/c.video.json", "{}")
        write("videos/d.video.json", promo.replace("\"promo\"", "\"../../x\""))
        write("videos/e.video.json", promo.replace("\"wide\":", "\"w --init-script=x\":"))
        write("videos/f.video.json", promo.replace("8.5", "\"long\""))
        write("videos/g h.video.json", promo)
        write("videos/promo.video.json", promo)

        val videos = load()

        assertEquals(listOf("a", "b", "c", "d", "e", "f", "g h", "promo"), videos.map { it.name })
        videos.dropLast(1).forEach {
            assertNotNull(it.name, it.problem)
            assertEquals(it.name, 0, it.files.size)
        }
        assertNull(videos.last().problem)
    }

    @Test
    fun testNoVideosFolder() {
        assertEquals(emptyList<Any>(), load())
    }

    @Test
    fun testReadsCustomDirectoryFromBuildIndexJson() {
        write(
            "build/store/videos/index.json",
            """{"schemaVersion":1,"directory":"promo/clips-root"}""",
        )
        write("promo/clips-root/launch.video.json", promo)
        write("build/store/videos/promo-es-419.mp4", modified = 2_000_000)

        val video = load().single()
        assertEquals("launch", video.name)
        assertEquals(VideoState.EXPORTED, video.files.first().state)

        write("promo/clips-root/clips/app.mov", modified = 3_000_000)
        assertEquals(VideoState.OUT_OF_DATE, load().single().files.first().state)
    }

    @Test
    fun testIgnoresEscapingOrCorruptIndexJson() {
        write("videos/promo.video.json", promo)
        write(
            "build/store/videos/index.json",
            """{"schemaVersion":1,"directory":"../../outside"}""",
        )
        assertEquals(listOf("promo"), load().map { it.name })

        write("build/store/videos/index.json", "{broken")
        assertEquals(listOf("promo"), load().map { it.name })
    }
}
