package dev.ribod.storestudio.video.cli

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.Socket
import java.net.URI

class PreviewServerTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var server: PreviewServer
    private lateinit var address: URI
    private lateinit var key: String

    @Before
    fun start() {
        val videos = VideoFolder(temporary.newFolder("app", "videos"))
        val create = OPERATIONS.single { it.name == "create" }
        create.run(videos, Args.parse(create, listOf("demo")))
        File(videos.root, "assets").mkdirs()
        Ffmpeg.run(
            listOf(
                Ffmpeg.ffmpeg, "-v", "error", "-f", "lavfi", "-i", "color=red:s=90x200:r=30:d=1",
                "-c:v", Ffmpeg.videoEncoder, "-b:v", "1M", File(videos.root, "assets/a.mp4").path,
            ),
        )
        server = PreviewServer(videos)
        address = URI(server.url("demo"))
        key = address.query.substringAfter("key=").substringBefore("&")
    }

    @After
    fun stop() = server.close()

    /** Raw requests, because Java does not let a client lie about its host or origin. */
    private fun askRaw(
        path: String,
        host: String = "127.0.0.1:${address.port}",
        given: String? = key,
        origin: String? = null,
        body: String? = null,
    ): String = Socket("127.0.0.1", address.port).use { socket ->
        val request = buildString {
            append("${if (body == null) "GET" else "POST"} $path HTTP/1.1\r\nHost: $host\r\n")
            given?.let { append("X-Chameleon-Key: $it\r\n") }
            origin?.let { append("Origin: $it\r\n") }
            body?.let { append("Content-Length: ${it.toByteArray().size}\r\n") }
            append("Connection: close\r\n\r\n${body.orEmpty()}")
        }
        socket.getOutputStream().write(request.toByteArray())
        socket.getInputStream().readBytes().decodeToString()
    }

    private fun ask(
        path: String,
        host: String = "127.0.0.1:${address.port}",
        given: String? = key,
        origin: String? = null,
        body: String? = null,
    ): Pair<Int, String> {
        val reply = askRaw(path, host, given, origin, body)
        return reply.substringAfter(' ').substringBefore(' ').toInt() to
            reply.substringAfter("\r\n\r\n")
    }

    @Test
    fun `only the page of this session can use the project`() {
        assertEquals(200, ask("/api/video?id=demo").first)
        assertEquals(403, ask("/api/video?id=demo", given = null).first)
        assertEquals(403, ask("/api/video?id=demo", given = "x".repeat(key.length)).first)
        assertEquals(403, ask("/api/video?id=demo", host = "evil.example:${address.port}").first)
        assertEquals(403, ask("/api/video?id=demo", origin = "https://evil.example").first)
        assertEquals(
            200,
            ask("/api/video?id=demo", origin = "http://127.0.0.1:${address.port}").first,
        )
    }

    @Test
    fun `the page finds every part of itself`() {
        val (status, page) = ask("/")
        assertEquals(200, status)
        val parts = Regex("(?:src|href)=\"([^\":]+)\"").findAll(page).map {
            it.groupValues[1]
        }.toList()
        assertEquals(3, parts.size)
        parts.forEach { assertEquals(it, 200, ask(it).first) }
    }

    @Test
    fun `files outside the videos folder are not served`() {
        assertEquals(400, ask("/api/file?path=../secret.txt").first)
        assertEquals(400, ask("/api/file?path=/etc/hosts").first)
        assertEquals(400, ask("/api/video?id=../demo").first)
        assertEquals(404, ask("/../build.gradle.kts").first)
    }

    @Test
    fun `frames past the end are the last one`() {
        val frameReply = askRaw("/api/frame?path=assets/a.mp4&step=0")
        assertTrue(frameReply.startsWith("HTTP/1.1 200"))
        assertTrue(
            "frames must not be cached by the browser",
            "Cache-control: no-store" in frameReply || "Cache-Control: no-store" in frameReply,
        )
        assertEquals(200, ask("/api/frame?path=assets/a.mp4&step=900").first)
        assertEquals(404, ask("/api/frame?path=assets/none.mp4&step=0").first)
    }

    @Test
    fun `the page changes the video with the same operations`() {
        val track =
            """{"name":"add-track","hash":"${hashNow()}","args":{"video":"demo","id":"back","type":"media"}}"""
        assertEquals(200, ask("/api/do", body = track).first)
        assertTrue("back" in ask("/api/video?id=demo").second)
        val duplicate =
            """{"name":"add-track","hash":"${hashNow()}","args":{"video":"demo","id":"back","type":"media"}}"""
        assertEquals(400, ask("/api/do", body = duplicate).first)
        assertEquals(400, ask("/api/do", body = "nonsense").first)
        assertEquals(405, ask("/api/do").first)
    }

    @Test
    fun `do allows only page operations and requires hash for changes`() {
        assertEquals(200, ask("/api/do", body = """{"name":"list","args":{}}""").first)
        assertEquals(200, ask("/api/do", body = """{"name":"platforms","args":{}}""").first)
        assertEquals(
            200,
            ask("/api/do", body = """{"name":"check","args":{"video":"demo"}}""").first,
        )
        val before = file.readText()
        assertEquals(
            400,
            ask(
                "/api/do",
                body = """{"name":"add-track","args":{"video":"demo","id":"x","type":"media"}}""",
            ).first,
        )
        assertEquals(before, file.readText())
        listOf("clips", "render", "pack", "unpack", "import", "preview", "export-midi")
            .forEach { forbidden ->
                assertEquals(
                    forbidden,
                    403,
                    ask(
                        "/api/do",
                        body = """{"name":"$forbidden","hash":"${hashNow()}","args":{}}""",
                    )
                        .first,
                )
            }
    }

    @Test
    fun `the page makes videos and copies but never on top of another`() {
        fun make(name: String, args: String) =
            ask("/api/do", body = """{"name":"$name","args":$args}""").first
        assertEquals(200, make("create", """{"video":"new"}"""))
        assertEquals(200, make("duplicate", """{"video":"demo","to":"copy"}"""))
        assertEquals(listOf("copy", "demo", "new"), videos.ids())
        assertEquals(400, make("create", """{"video":"demo"}"""))
        assertEquals(400, make("duplicate", """{"video":"new","to":"demo"}"""))
        assertEquals(400, make("create", """{"video":"../out"}"""))
    }

    @Test
    fun `files dropped on the page are copied to assets and recordings become clips`() {
        fun send(name: String, content: ByteArray, hash: String = hashNow()) = URI(
            "http://127.0.0.1:${address.port}/api/import?id=demo&name=$name&hash=$hash",
        ).toURL().openConnection().let { it as java.net.HttpURLConnection }.run {
            setRequestProperty("X-Chameleon-Key", key)
            doOutput = true
            outputStream.use { it.write(content) }
            responseCode to (if (responseCode < 400) inputStream else errorStream)
                .readBytes().decodeToString()
        }
        val recording = File(videos.root, "assets/a.mp4").readBytes()
        val (status, answer) = send("my%20app.mp4", recording)
        assertEquals(answer, 200, status)
        assertTrue(""""clip":"my-app"""" in answer)
        assertTrue(""""src": "assets/my-app.mp4"""" in file.readText())
        assertEquals("the same one again", 200, send("my%20app.mp4", recording).first)
        assertEquals(409, send("other.mp4", recording, hash = "old").first)

        assertEquals(400, send("run.sh", "echo".toByteArray()).first)
        assertEquals(400, send("fake.png", "not a picture".toByteArray()).first)
        assertEquals(200, send("..%2F..%2Fletter.ttf", ByteArray(8)).first)
        assertEquals("another one", 400, send("..%2F..%2Fletter.ttf", ByteArray(9)).first)
        assertEquals(
            listOf("-..-letter.ttf", "a.mp4", "my-app.mp4"),
            File(videos.root, "assets").list()!!.sorted(),
        )
        assertEquals(emptyList<String>(), File(videos.build, "uploads").list()!!.toList())
    }

    @Test
    fun `lists the files of the project and draws them small`() {
        val list = ask("/api/do", body = """{"name":"assets","args":{}}""").second
        assertTrue("video  demo.video.json  1080x1920  15 s  en-US" in list)
        assertTrue("clip  assets/a.mp4  90x200  1.0 s" in list)
        Ffmpeg.run(
            listOf(
                Ffmpeg.ffmpeg,
                "-v",
                "error",
                "-f",
                "lavfi",
                "-i",
                "sine=d=1",
                File(videos.root, "assets/s.wav").path,
            ),
        )
        listOf("demo.video.json", "assets/a.mp4", "assets/s.wav").forEach { path ->
            val reply = askRaw("/api/thumbnail?path=$path&width=100")
            assertTrue(path, "200" in reply.lines().first() && "image/png" in reply)
        }
        assertEquals(400, ask("/api/thumbnail?path=../../secret.png").first)
        val item = java.net.URLEncoder.encode("""{"color":"#FF0000"}""", Charsets.UTF_8)
        val sample = askRaw("/api/sample?type=media&item=$item&frames=2")
        assertTrue("200" in sample.lines().first() && "image/png" in sample)
        assertEquals(400, ask("/api/sample?type=media&item=$item&other=2").first)
        assertEquals(400, ask("/api/thumbnail?path=assets/none.png").first)
    }

    @Test
    fun `video returns every clip mark and zone and tracks asset changes`() {
        File(videos.root, "assets/a.clip.json").writeText(
            """{"marks":{"intro":0.2,"unusedMark":0.5},
            "zones":{"cta":[[0,0,0,1,0.1]],"unusedZone":[[0,0,0,1,0.1]]}}""",
        )
        videos.edit("demo") {
            it.merged(
                Json.parseToJsonElement(
                    """{"clips":{"app":{"src":"assets/a.mp4"}},"tracks":[
                    {"id":"d","type":"device","items":[{"id":"i","start":0,"end":1,"clip":"app"}]}]}""",
                ).jsonObject,
            )
        }
        val first = Json.parseToJsonElement(ask("/api/video?id=demo").second).jsonObject
        val resolved = first.getValue("resolved").jsonPrimitive.content
        assertTrue("unusedMark" in resolved)
        assertTrue("unusedZone" in resolved)
        assertFalse("unusedZone" in file.readText())
        val stamp1 = first.getValue(
            "files",
        ).jsonObject.getValue("assets/a.mp4").jsonPrimitive.content

        val clip = File(videos.root, "assets/a.mp4")
        clip.setLastModified(clip.lastModified() + 5_000)
        val second = Json.parseToJsonElement(ask("/api/video?id=demo").second).jsonObject
        val stamp2 = second.getValue(
            "files",
        ).jsonObject.getValue("assets/a.mp4").jsonPrimitive.content
        assertNotEquals(stamp1, stamp2)
    }

    @Test
    fun `vector drawables are cached when unchanged and redrawn when a colour changes`() {
        val appRoot = temporary.newFolder("vec-app")
        File(appRoot, "settings.gradle.kts").writeText("")
        val drawableDir = File(appRoot, "app/src/main/res/drawable").apply { mkdirs() }
        val valuesDir = File(appRoot, "app/src/main/res/values").apply { mkdirs() }
        val colorsXml = File(valuesDir, "colors.xml").apply {
            writeText("<resources><color name=\"brand\">#3A1C8C</color></resources>")
        }
        val iconXml = File(drawableDir, "ic_box.xml").apply {
            writeText(
                "<vector xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                    "android:viewportWidth=\"24\" android:viewportHeight=\"24\">" +
                    "<path android:fillColor=\"@color/brand\" " +
                    "android:pathData=\"M2,2 L22,2 L22,22 L2,22 Z\"/>" +
                    "</vector>",
            )
        }
        val vecVideos = VideoFolder(File(appRoot, "videos").apply { mkdirs() }, appRoot)
        File(vecVideos.root, "vec.video.json").writeText(
            """{"schemaVersion":1,"id":"vec","size":"64x64","duration":2,"locales":["en-US"],
            "tracks":[{"id":"m","type":"media","items":""" +
                """[{"id":"i","start":0,"end":2,"image":"@drawable/ic_box"}]}]}""",
        )
        PreviewServer(vecVideos).use { vecServer ->
            val vecUri = URI(vecServer.url("vec"))
            val vecKey = vecUri.query.substringAfter("key=").substringBefore("&")
            fun askVec(): JsonObject = Socket("127.0.0.1", vecUri.port).use { socket ->
                val req = "GET /api/video?id=vec HTTP/1.1\r\nHost: 127.0.0.1:${vecUri.port}\r\n" +
                    "X-Chameleon-Key: $vecKey\r\nConnection: close\r\n\r\n"
                socket.getOutputStream().write(req.toByteArray())
                val body = socket.getInputStream().readBytes().decodeToString()
                    .substringAfter("\r\n\r\n")
                Json.parseToJsonElement(body).jsonObject
            }

            val first = askVec()
            val path = "resource:app/src/main/res/drawable/ic_box.xml"
            val stamp1 = first.getValue("files").jsonObject.getValue(path).jsonPrimitive.content
            val png = File(vecVideos.build, "resources").listFiles()!!.single()
            // Overwrite cached PNG without touching XML or colors.xml: idle check must not redraw
            val sentinel = "not-redrawn".toByteArray()
            png.writeBytes(sentinel)
            askVec()
            assertEquals("not-redrawn", png.readText())

            // Changing a referenced colour must redraw the vector and change its stamp
            colorsXml.writeText("<resources><color name=\"brand\">#FF0000</color></resources>")
            colorsXml.setLastModified(colorsXml.lastModified() + 5_000)
            val afterColor = askVec()
            val stamp2 = afterColor.getValue(
                "files",
            ).jsonObject.getValue(path).jsonPrimitive.content
            assertNotEquals("not-redrawn", png.readText())
            assertNotEquals(stamp1, stamp2)

            // Touching the vector XML itself must also update its stamp
            iconXml.writeText(iconXml.readText().replace("L22,22", "L20,20"))
            iconXml.setLastModified(iconXml.lastModified() + 5_000)
            val afterXml = askVec()
            val stamp3 = afterXml.getValue("files").jsonObject.getValue(path).jsonPrimitive.content
            assertNotEquals(stamp2, stamp3)
        }
    }

    @Test
    fun `heard sound map is bounded and evicts the oldest entries`() {
        val wav = tinyWav()
        val items = (1..66).map { i ->
            File(videos.root, "assets/s$i.wav").writeBytes(wav)
            """{"id":"a$i","start":0,"end":1,"src":"assets/s$i.wav"}"""
        }
        videos.edit("demo") {
            it.merged(
                Json.parseToJsonElement(
                    """{"tracks":[{"id":"aud","type":"audio","items":[${items.joinToString(
                        ",",
                    )}]}]}""",
                ).jsonObject,
            )
        }
        val reply = Json.parseToJsonElement(
            ask("/api/sounds?id=demo&locale=en-US").second,
        ).jsonObject
        val names = reply.getValue("sounds").jsonArray.map {
            it.jsonObject.getValue("name").jsonPrimitive.content
        }
        assertEquals(66, names.size)
        // Oldest two entries were evicted past MAX_HEARD (64), newest entry is served
        assertEquals(404, ask("/api/sound?name=${names.first()}").first)
        assertEquals(404, ask("/api/sound?name=${names[1]}").first)
        assertEquals(200, ask("/api/sound?name=${names.last()}").first)
    }

    private fun tinyWav(): ByteArray {
        val samples = 441
        val dataSize = samples * 2
        val buf = java.nio.ByteBuffer.allocate(
            44 + dataSize,
        ).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray()).putInt(36 + dataSize).put("WAVE".toByteArray())
        buf.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(44100).putInt(44100 * 2).putShort(2).putShort(16)
        buf.put("data".toByteArray()).putInt(dataSize)
        return buf.array()
    }

    private val videos get() = VideoFolder(File(temporary.root, "app/videos"))
    private val file get() = File(temporary.root, "app/videos/demo.video.json")

    private fun body(vararg values: Pair<String, String>) =
        JsonObject(values.associate { (name, value) -> name to JsonPrimitive(value) }).toString()

    private fun change(duration: Int, hash: String) = ask(
        "/api/do",
        body = """{"name":"set-video","hash":"$hash",""" +
            """"args":{"video":"demo","values":{"duration":$duration}}}""",
    )

    private fun hashNow() = VideoFolder.hash(file.readText())

    private fun String.field(name: String) =
        Json.parseToJsonElement(this).jsonObject.getValue(name).jsonPrimitive.content

    @Test
    fun `the page gets the file and what is drawn, each with its hash`() {
        val reply = ask("/api/video?id=demo").second
        assertEquals(file.readText(), reply.field("file"))
        assertEquals(hashNow(), reply.field("fileHash"))
        assertEquals(VideoFolder.hash(reply.field("resolved") + "{}"), reply.field("resolvedHash"))
    }

    @Test
    fun `a change made for another file is a conflict and leaves it alone`() {
        val old = hashNow()
        val (status, reply) = change(10, old)
        assertEquals(200, status)
        assertEquals(hashNow(), reply.field("hash"))
        val saved = file.readText()
        assertEquals(409, change(12, old).first)
        assertEquals(saved, file.readText())
    }

    @Test
    fun `undo puts back the text exactly as it was written`() {
        file.writeText(
            """{"schemaVersion":1,"id":"demo","size":"1080x1920","duration":15,"locales":["en-US"]}""",
        )
        val before = file.readText()
        val after = change(10, hashNow()).second.field("hash")
        val (status, reply) =
            ask("/api/restore", body = body("id" to "demo", "hash" to after, "text" to before))
        assertEquals(200, status)
        assertEquals(before, file.readText())
        assertEquals(VideoFolder.hash(before), reply.field("hash"))
    }

    @Test
    fun `undo is refused after an outside change`() {
        val before = file.readText()
        val after = change(10, hashNow()).second.field("hash")
        videos.edit("demo") { it.merged(JsonObject(mapOf("fps" to JsonPrimitive(30)))) }
        val outside = file.readText()
        val restore = body("id" to "demo", "hash" to after, "text" to before)
        assertEquals(409, ask("/api/restore", body = restore).first)
        assertEquals(outside, file.readText())
        val broken = body("id" to "demo", "hash" to hashNow(), "text" to "nonsense")
        assertEquals(400, ask("/api/restore", body = broken).first)
        assertEquals(outside, file.readText())
    }

    private fun exportUntil(status: String): String {
        val limit = System.nanoTime() + 60_000_000_000L
        while (true) {
            val reply = ask("/api/export").second
            if (reply.field("status") == status) return reply
            assertTrue(reply, reply.field("status") == "running" && System.nanoTime() < limit)
            Thread.sleep(20)
        }
    }

    private fun export(duration: Int) {
        videos.edit("demo") {
            it.merged(
                JsonObject(
                    mapOf(
                        "size" to JsonPrimitive("64x64"),
                        "duration" to JsonPrimitive(duration),
                    ),
                ),
            )
        }
        assertEquals(200, ask("/api/export", body = body("video" to "demo")).first)
    }

    private fun exported() = videos.build.listFiles().orEmpty().map { it.name }
        .filter { it.endsWith(".mp4") }

    @Test
    fun `an export tells where the file is`() {
        export(1)
        val reply = exportUntil("done")
        assertEquals(listOf("demo-en-US.mp4"), exported())
        assertTrue(reply, "demo-en-US.mp4" in reply)
    }

    @Test
    fun `a cancelled export leaves no file, and only one runs at a time`() {
        export(600)
        assertEquals(400, ask("/api/export", body = body("video" to "demo")).first)
        assertEquals(200, ask("/api/export/cancel", body = "{}").first)
        exportUntil("cancelled")
        assertEquals(emptyList<String>(), exported())
    }

    @Test
    fun `new addresses need the key too`() {
        val restore = body("id" to "demo", "hash" to hashNow(), "text" to "{}")
        val render = body("video" to "demo")
        assertEquals(403, ask("/api/restore", given = null, body = restore).first)
        assertEquals(403, ask("/api/export", given = null).first)
        assertEquals(403, ask("/api/export", given = null, body = render).first)
        assertEquals(403, ask("/api/export/cancel", given = null, body = "{}").first)
        assertEquals(403, ask("/api/export", origin = "https://evil.example", body = render).first)
        assertEquals(405, ask("/api/restore").first)
        assertEquals("idle", ask("/api/export").second.field("status"))
    }
}
