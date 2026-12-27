package dev.ribod.storestudio.video.cli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FormatsTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val videos by lazy { VideoFolder(temporary.newFolder("app", "videos")) }

    private fun cli(vararg words: String): String {
        val operation = OPERATIONS.single { it.name == words[0] }
        return operation.run(videos, Args.parse(operation, words.drop(1))).text
    }

    private fun refuses(vararg words: String): String =
        assertThrows(VideoException::class.java) { cli(*words) }.message!!

    @Before
    fun sample() {
        cli("create", "demo", "--size", "108x192", "--duration", "16")
        cli("add-track", "demo", "--id", "back", "--type", "media")
        cli("add", "demo", "--track", "back", "--item", item("blue", "\"color\":\"#0000FF\""))
    }

    private fun item(id: String, rest: String) = """{"id":"$id","start":0,"end":16,$rest}"""

    @Test
    fun `a format changes only what is different and follows the rest`() {
        cli("format", "demo", "--name", "wide", "--size", "192x108")
        val red = """{"color":"#FF0000"}"""
        cli("set", "demo", "--id", "blue", "--values", red, "--format", "wide")
        assertEquals(108 to 192, videos.load("demo").let { it.width to it.height })
        assertEquals(192 to 108, videos.load("demo", "wide").let { it.width to it.height })
        assertTrue("#0000FF" in videos.load("demo").tracks.toString())
        assertTrue("#FF0000" in videos.load("demo", "wide").tracks.toString())
        // What was not changed there still comes from the video
        cli("set", "demo", "--id", "blue", "--values", """{"drift":0.2}""")
        assertTrue("drift=0.2" in videos.load("demo", "wide").tracks.toString())
        cli("remove", "demo", "--id", "blue", "--format", "wide")
        assertEquals(1, videos.load("demo").tracks.single().items.size)
        assertEquals(0, videos.load("demo", "wide").tracks.single().items.size)
        cli("format", "demo", "--name", "wide", "--remove", "yes")
        assertTrue("formats" !in cli("show", "demo"))
    }

    @Test
    fun `a wrong format is not saved and says which one it is`() {
        cli("format", "demo", "--name", "wide", "--size", "192x108")
        val before = cli("show", "demo")
        val late = """{"end":20}"""
        assertTrue(
            "wide/blue" in
                refuses("set", "demo", "--id", "blue", "--values", late, "--format", "wide"),
        )
        refuses("set", "demo", "--id", "nobody", "--values", late, "--format", "wide")
        refuses("set", "demo", "--id", "blue", "--values", late, "--format", "nope")
        assertEquals(before, cli("show", "demo"))
        // Taking away something a format changes would leave that change without an owner
        cli("set", "demo", "--id", "blue", "--values", """{"drift":0.2}""", "--format", "wide")
        assertTrue("does not exist" in refuses("remove", "demo", "--id", "blue"))
    }

    @Test
    fun `each platform gets the shape, frames and size it asks for`() {
        val advice = refuses("check", "demo", "--for", "youtube")
        assertTrue("format demo --name youtube --size 1920x1080" in advice)
        cli("format", "demo", "--name", "tall", "--size", "886x1920")
        assertTrue("30 frames per second" in cli("check", "demo", "--for", "app-store-iphone"))
        val file = File(
            cli("render", "demo", "--for", "app-store-iphone", "--to", "0.5", "--width", "88"),
        )
        assertEquals("demo-tall-app-store-iphone-en-US-part.mp4", file.name)
        assertEquals("30/1", Ffmpeg.probe(file).frameRate)
        assertEquals(1080, platform("tiktok").widthFor(videos.load("demo")))
        cli("format", "demo", "--name", "tall", "--duration", "40")
        assertTrue("15 to 30 seconds" in refuses("render", "demo", "--for", "app-store-iphone"))
    }

    @Test
    fun `render writes one file for each format`() {
        cli("format", "demo", "--name", "wide", "--size", "192x108")
        val names = cli("render", "demo", "--format", "all", "--to", "0.1").lines()
            .map { File(it).name }
        assertEquals(listOf("demo-en-US-part.mp4", "demo-wide-en-US-part.mp4"), names)
    }

    @Test
    fun `the benchmark says how long the whole video takes and leaves nothing behind`() {
        val said = cli("benchmark", "demo", "--seconds", "0.2")
        assertTrue(said, "Whole video: about" in said && "Each frame:" in said)
        assertTrue(!videos.build.exists() || videos.build.walk().none { it.extension == "mp4" })
    }
}
