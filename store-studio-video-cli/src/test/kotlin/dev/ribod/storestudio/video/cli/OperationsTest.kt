package dev.ribod.storestudio.video.cli

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class OperationsTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val videos by lazy { VideoFolder(temporary.newFolder("app", "videos")) }

    private fun cli(vararg words: String): String {
        val operation = OPERATIONS.single { it.name == words[0] }
        return operation.run(videos, Args.parse(operation, words.drop(1))).text
    }

    private fun refuses(vararg words: String): String =
        assertThrows(VideoException::class.java) { cli(*words) }.message!!

    private fun sample() {
        cli("create", "demo", "--duration", "10", "--locales", "es-419,en-US")
        cli("add-track", "demo", "--id", "back", "--type", "media")
        cli(
            "add",
            "demo",
            "--track",
            "back",
            "--item",
            """{"id":"blue","start":0,"end":4,"color":"#0000FF"}""",
        )
    }

    @Test
    fun `a video is built, changed and shown with commands`() {
        sample()
        cli(
            "add",
            "demo",
            "--track",
            "back",
            "--item",
            """{"start":4,"end":6.1,"color":"#00FF00"}""",
        )
        cli("set", "demo", "--id", "blue", "--values", """{"color":"#112233","drift":0.1}""")
        cli("move", "demo", "--id", "back-1", "--start", "5.2")
        cli("set", "demo", "--id", "blue", "--values", """{"drift":null}""")
        assertEquals(
            """
            {
              "schemaVersion": 1,
              "id": "demo",
              "size": "1080x1920",
              "duration": 10,
              "locales": ["es-419", "en-US"],
              "tracks": [
                {
                  "id": "back",
                  "type": "media",
                  "items": [
                    { "id": "blue", "start": 0, "end": 4, "color": "#112233" },
                    { "id": "back-1", "start": 5.2, "end": 7.3, "color": "#00FF00" }
                  ]
                }
              ]
            }
            """.trimIndent() + "\n",
            cli("show", "demo"),
        )
        cli("remove", "demo", "--id", "back-1")
        cli("duplicate", "demo", "--to", "copy")
        assertEquals("copy\ndemo", cli("list"))
        assertEquals("Everything is fine", cli("check", "copy"))
        assertTrue(File(videos.build, "backups").listFiles()!!.isNotEmpty())
    }

    @Test
    fun `an invalid change leaves the file as it was`() {
        sample()
        val before = videos.text("demo")
        assertTrue(
            "green" in refuses("set", "demo", "--id", "blue", "--values", """{"color":"green"}"""),
        )
        assertTrue("after the video" in refuses("move", "demo", "--id", "blue", "--start", "8"))
        assertTrue(
            "colour" in
                refuses("set", "demo", "--id", "blue", "--values", """{"colour":"#000000"}"""),
        )
        refuses("set", "demo", "--id", "nobody", "--values", "{}")
        refuses("set", "demo", "--id", "blue", "--values", "nonsense")
        refuses("set-video", "demo", "--values", """{"id":"other"}""")
        refuses("move", "demo", "--id", "blue")
        refuses("move", "demo", "--id", "blue", "--start", "soon")
        refuses("create", "demo")
        refuses("show", "../demo")
        assertEquals(before, videos.text("demo"))
    }

    @Test
    fun `a change over an older version is refused`() {
        sample()
        val seen = VideoFolder.hash(videos.text("demo"))
        cli("set", "demo", "--id", "blue", "--values", """{"color":"#112233"}""")
        assertThrows(VideoException::class.java) { videos.edit("demo", expected = seen) { it } }
    }

    @Test
    fun `a video cannot name files outside its folder`() {
        sample()
        temporary.newFile("secret.png")
        val item = """{"start":0,"end":1,"image":"../../secret.png"}"""
        assertTrue("outside" in refuses("add", "demo", "--track", "back", "--item", item))
    }

    @Test
    fun `a recording becomes a clip with its marks and zones`() {
        sample()
        val recording = temporary.newFile("my app.mp4").also { it.delete() }
        Ffmpeg.run(
            listOf(
                Ffmpeg.ffmpeg, "-v", "error", "-f", "lavfi", "-i", "color=red:s=90x200:r=30:d=1",
                "-c:v", Ffmpeg.videoEncoder, "-b:v", "1M", recording.path,
            ),
        )
        cli("import", "demo", "--file", recording.path, "--clip", "app", "--locale", "es-419")
        cli("mark", "demo", "--clip", "app", "--name", "card", "--second", "0.5")
        val zone = "--x 0.1 --y 0.2 --width 0.5 --height 0.1".split(' ').toTypedArray()
        cli("zone", "demo", "--clip", "app", "--name", "card", *zone)
        val clip = videos.load("demo").clips.getValue("app")
        assertEquals(mapOf("es-419" to "assets/my-app.mp4"), clip.src.byLocale)
        assertEquals(0.5, clip.marks.getValue("card").shared!!, 0.0)
        assertEquals(0.35, clip.zones.getValue("card").shared!!.at(0.0).centerX, 1e-9)
        assertTrue(File(videos.root, "assets/my-app.mp4").isFile)
    }

    private fun mcp(method: String, params: String = "{}"): JsonObject {
        val request = """{"jsonrpc":"2.0","id":7,"method":"$method","params":$params}"""
        return McpServer(videos, "test").answer(request)!!
    }

    private fun tool(name: String, arguments: Map<String, JsonElement>): JsonObject {
        val params = JsonObject(
            mapOf(
                "name" to JsonPrimitive(name),
                "arguments" to JsonObject(arguments),
            ),
        )
        return mcp("tools/call", params.toString()).getValue("result").jsonObject
    }

    @Test
    fun `agents have the same operations as the commands`() {
        assertEquals("2.0", mcp("initialize").getValue("jsonrpc").jsonPrimitive.content)
        val tools = mcp("tools/list").getValue("result").jsonObject.getValue("tools").jsonArray
        assertEquals(
            OPERATIONS.map {
                it.name
            },
            tools.map { it.jsonObject.getValue("name").jsonPrimitive.content },
        )
        tools.zip(OPERATIONS).forEach { (tool, operation) ->
            val schema = tool.jsonObject.getValue("inputSchema").jsonObject
            assertEquals(
                operation.params.map {
                    it.name
                },
                schema.getValue("properties").jsonObject.keys.toList(),
            )
        }
    }

    @Test
    fun `an agent and a command leave the same file`() {
        sample()
        cli("duplicate", "demo", "--to", "other")
        val values = """{"color":"#445566","opacity":0.5}"""
        cli("set", "demo", "--id", "blue", "--values", values)
        val set = tool(
            "set",
            mapOf(
                "video" to JsonPrimitive("other"),
                "id" to JsonPrimitive("blue"),
                "values" to Json.parseToJsonElement(values),
            ),
        )
        assertEquals("false", set.getValue("isError").jsonPrimitive.content)
        assertEquals(videos.text("demo").replace("\"demo\"", "\"other\""), videos.text("other"))

        val failed = tool(
            "set",
            mapOf(
                "video" to JsonPrimitive("other"),
                "id" to JsonPrimitive("blue"),
            ),
        )
        assertEquals("true", failed.getValue("isError").jsonPrimitive.content)
    }

    @Test
    fun `an agent sees the frame it asks for`() {
        sample()
        val frame = tool("frame", mapOf("video" to JsonPrimitive("demo"), "at" to JsonPrimitive(1)))
        val picture = frame.getValue("content").jsonArray[1].jsonObject
        assertEquals("image/png", picture.getValue("mimeType").jsonPrimitive.content)
        assertTrue(picture.getValue("data").jsonPrimitive.content.startsWith("iVBOR"))
    }

    @Test
    fun `notifications and broken messages do not stop the server`() {
        val server = McpServer(videos, "test")
        assertEquals(
            null,
            server.answer("""{"jsonrpc":"2.0","method":"notifications/initialized"}"""),
        )
        assertTrue("error" in server.answer("nonsense")!!)
        assertTrue("error" in server.answer("""{"jsonrpc":"2.0","id":1,"method":"nope"}""")!!)
    }

    @Test
    fun `preview through mcp reuses the already running server`() {
        sample()
        cli("duplicate", "demo", "--to", "other")
        McpServer(videos, "test").use { server ->
            fun callPreview(video: String): String {
                val request = """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":""" +
                    """{"name":"preview","arguments":{"video":"$video"}}}"""
                return server.answer(request)!!.getValue("result").jsonObject
                    .getValue("content").jsonArray[0].jsonObject
                    .getValue("text").jsonPrimitive.content
            }
            val first = java.net.URI(callPreview("demo"))
            val second = java.net.URI(callPreview("demo"))
            val third = java.net.URI(callPreview("other"))
            assertEquals(first, second)
            assertEquals(first.port, third.port)
            assertEquals(
                first.query.substringBefore("&"),
                third.query.substringBefore("&"),
            )
            assertTrue(third.query.endsWith("video=other"))
        }
    }

    @Test
    fun `sample draws an element that is in no video, as many times as asked`() {
        fun picture(vararg words: String) =
            File(cli("sample", "--type", "media", "--width", "64", *words))
        val waves = """{"colors":["#000000","#FFFFFF"],"motion":"waves"}"""
        val strip = picture("--item", waves, "--frames", "3")
        val size = javax.imageio.ImageIO.read(strip).run { width to height }
        assertEquals(64 * 3 to 36, size)
        assertEquals(strip, picture("--item", waves, "--frames", "3"))
        assertTrue(strip != picture("--item", waves, "--frames", "4"))
        assertTrue(videos.ids().isEmpty())
        assertTrue("font" in refuses("sample", "--type", "text", "--item", """{"text":"Hi"}"""))
        refuses("sample", "--type", "media", "--item", """{"motion":"nope"}""")
        refuses("sample", "--type", "audio", "--item", "{}")
        val drums = arrayOf("--type", "notes", "--track", """{"instrument":"drums"}""")
        val hit = File(cli("sample", *drums, "--item", """{"notes":["0 kick 1"]}"""))
        assertTrue(hit.name.endsWith(".wav") && hit.length() > 10_000)
        assertTrue("C4" in refuses("sample", *drums, "--item", """{"notes":["0 C4 1"]}"""))
        refuses("sample", "--type", "media", "--item", """{"image":"../../secret.png"}""")
    }
}
