package dev.ribod.storestudio.video.cli

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import dev.ribod.storestudio.video.model.VideoJson
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.nio.file.Files
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The page with the canvas, only for this computer. Another page open in the same browser cannot
 * use it: every request needs the key of this session, the right host and the right origin.
 */
class PreviewServer(private val folder: VideoFolder, port: Int = 0) : AutoCloseable {
    private val key = ByteArray(18).also(SecureRandom()::nextBytes).joinToString("") {
        "%02x".format(it)
    }
    private val frames = ClipFrames(folder)
    private val export = ExportJob(folder)
    private val threads = Executors.newFixedThreadPool(8) { task ->
        Thread(task, "chameleon-preview").apply { isDaemon = true }
    }
    private val server = HttpServer.create(
        InetSocketAddress(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), port),
        0,
    )
    private val hosts = listOf("127.0.0.1", "localhost").map { "$it:${server.address.port}" }

    init {
        server.executor = threads
        server.createContext("/") { exchange -> exchange.use(::answer) }
        server.start()
    }

    fun url(video: String): String =
        "http://127.0.0.1:${server.address.port}/?key=$key&video=$video"

    private val closed = AtomicBoolean(false)

    private class Reply(val status: Int, val type: String, val body: ByteArray)

    private fun answer(exchange: HttpExchange) {
        val reply = try {
            if (allowed(exchange)) {
                route(exchange)
            } else {
                text(403, "Open the page from the address Chameleon gave")
            }
        } catch (e: ConflictException) {
            text(409, e.message.orEmpty())
        } catch (e: VideoException) {
            text(400, e.message.orEmpty())
        } catch (e: Exception) {
            text(500, "${e::class.simpleName}: ${e.message}")
        }
        exchange.requestBody.close()
        exchange.responseHeaders.apply {
            set("Content-Type", reply.type)
            set("X-Content-Type-Options", "nosniff")
            set("Referrer-Policy", "no-referrer")
            set("Cross-Origin-Resource-Policy", "same-origin")
            set("Cache-Control", "no-store")
        }
        exchange.sendResponseHeaders(reply.status, reply.body.size.toLong().takeIf { it > 0 } ?: -1)
        if (reply.body.isNotEmpty()) exchange.responseBody.write(reply.body)
    }

    private fun allowed(exchange: HttpExchange): Boolean {
        val headers = exchange.requestHeaders
        if (headers.getFirst("Host") !in hosts) return false
        val origin = headers.getFirst("Origin")
        if (origin != null && origin.removePrefix("http://") !in hosts) return false
        // The program itself has nothing private; everything about the project needs the key
        if (!exchange.requestURI.path.startsWith("/api/")) return true
        val given = headers.getFirst("X-Chameleon-Key").orEmpty()
        return MessageDigest.isEqual(given.toByteArray(), key.toByteArray())
    }

    private fun route(exchange: HttpExchange): Reply {
        val query = exchange.requestURI.rawQuery.orEmpty().split('&').filter { '=' in it }
            .associate {
                it.substringBefore('=') to
                    URLDecoder.decode(it.substringAfter('='), "UTF-8")
            }
        fun given(name: String) = query[name] ?: throw VideoException("$name is missing")
        val path = exchange.requestURI.path
        if (exchange.requestMethod != if (path in CHANGES) "POST" else "GET") {
            if (path != "/api/export") return text(405, "Not allowed")
        }
        fun body() = try {
            Json.parseToJsonElement(
                exchange.requestBody.readNBytes(MAX_BODY).decodeToString(),
            ) as JsonObject
        } catch (_: Exception) {
            throw VideoException("Not valid JSON")
        }
        return when (path) {
            "/api/video" -> video(given("id"), query["format"]?.ifEmpty { null })

            "/api/file" -> file(folder.asset(given("path")))

            "/api/frame" ->
                frames.picture(given("path"), given("step").toIntOrNull() ?: 0, width(query))
                    ?.let(::file) ?: text(404, "There is no frame")

            // How many times higher than wide the clip is
            "/api/shape" -> Ffmpeg.probe(folder.asset(given("path")))
                .let { text(200, (it.height.toDouble() / it.width).toString()) }

            "/api/changes" -> frames.changes(given("path"), width(query))
                ?.let { text(200, it) } ?: text(404, "There is no frame")

            "/api/thumbnail" -> run("thumbnail", "file" to given("path"), "width" to query["width"])
                .picture?.let(::file) ?: text(404, "There is no picture")

            "/api/sample" -> file(
                File(run("sample", *(query - "key").toList().toTypedArray()).text),
            )

            "/api/import" -> import(exchange, given("id"), given("name"), given("hash"))

            "/api/sounds" -> sounds(given("id"), given("locale"), query["format"]?.ifEmpty { null })

            "/api/sound" -> heard[given("name")]?.let { file(it) } ?: text(404, "There is no sound")

            "/api/do" -> operation(body())

            "/api/restore" -> restore(body())

            "/api/export" -> when (exchange.requestMethod) {
                "GET" -> json(export.state())
                "POST" -> json(export.start(body()))
                else -> text(405, "Not allowed")
            }

            "/api/export/cancel" -> json(export.cancel())

            else -> program(path)
        }
    }

    /** The file as written, which changes are made against, and the video as it is drawn. */
    private fun video(id: String, format: String?): Reply {
        val file = folder.text(id)
        val video = folder.openText(file, format, onlyUsed = false)
        val resolved = VideoJson.format(video.tree)
        // The page also follows the changes of the videos used as clips and of the app texts
        val innerLoaded = folder.inner(video.project).keys.associateWith {
            folder.openFile(it, video.project.locales, format, onlyUsed = false)
        }
        val inner = innerLoaded.mapValues { VideoJson.format(it.value.tree) }
        val filePaths = (listOf(video.project) + innerLoaded.values.map { it.project })
            .flatMap { folder.files(it) }.map { it.second }
            .filterNot(VideoFolder::isVideo).distinct().sorted()
        return json(
            buildJsonObject {
                put("file", file)
                put("fileHash", VideoFolder.hash(file))
                put("resolved", resolved)
                put("resolvedHash", VideoFolder.hash(resolved + inner))
                putJsonObject("inner") { inner.forEach { (path, it) -> put(path, it) } }
                putJsonObject("files") {
                    filePaths.forEach { path ->
                        val asset = runCatching { folder.asset(path) }.getOrNull()
                            ?.takeIf { it.isFile }
                        if (asset != null) put(path, "${asset.length()}-${asset.lastModified()}")
                    }
                }
            },
        )
    }

    private val heard: MutableMap<String, File> = Collections.synchronizedMap(
        object : LinkedHashMap<String, File>(MAX_HEARD, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, File>) =
                size > MAX_HEARD
        },
    )

    /** Everything that sounds in one language, with the notes already made into files. */
    private fun sounds(id: String, locale: String, format: String?): Reply {
        val problems = mutableListOf<String>()
        val all = Soundtrack.of(folder, folder.load(id, format), locale, problems::add)
        return json(
            buildJsonObject {
                putJsonArray("sounds") {
                    all.sounds.forEach { sound ->
                        val name = VideoFolder.hash("${sound.file} ${sound.file.lastModified()}")
                        heard[name] = sound.file
                        addJsonObject {
                            put("name", name)
                            put("track", sound.track)
                            put("start", sound.start)
                            put("end", sound.end)
                            put("from", sound.from)
                            put("volume", sound.volume)
                            put("fadeIn", sound.fadeIn)
                            put("fadeOut", sound.fadeOut)
                        }
                    }
                }
                putJsonArray("problems") { problems.forEach { add(it) } }
            },
        )
    }

    /** `{ "name": "set", "args": { … }, "hash": … }`, the same operations as the commands. */
    private fun operation(request: JsonObject): Reply {
        val name = request.string("name")
        if (name !in PAGE_READ && name !in PAGE_WRITE) {
            return text(403, "Operation $name is not allowed from the page")
        }
        val operation = OPERATIONS.firstOrNull { it.name == name }
            ?: return text(404, "There is no operation $name")
        val args = Args.of(operation, (request["args"] as? JsonObject).orEmpty())
        val expected = request.string("hash")
        if (expected == null) {
            if (name !in PAGE_READ) throw VideoException("hash is missing")
            return json(buildJsonObject { put("text", operation.run(folder, args).text) })
        }
        val (outcome, hash) = folder.expecting(expected) { operation.run(folder, args) }
        return json(
            buildJsonObject {
                put("text", outcome.text)
                put("hash", hash)
            },
        )
    }

    private fun run(name: String, vararg args: Pair<String, String?>): Outcome {
        val operation = OPERATIONS.single { it.name == name }
        val words = args.flatMap { (key, value) ->
            value?.let { listOf("--$key", it) }.orEmpty()
        }
        return operation.run(folder, Args.parse(operation, words))
    }

    /** A file dropped on the page. A recording is also made a clip of the video. */
    private fun import(exchange: HttpExchange, id: String, name: String, hash: String): Reply {
        val clean = name.replace(Regex("[^A-Za-z0-9._-]"), "-").trimStart('.')
        val type = AssetType.of(clean) ?: throw VideoException(
            "$name cannot be used. Files can end in " +
                AssetType.entries.flatMap { it.endings.toList() }.joinToString(),
        )
        val uploads = File(folder.build, "uploads").apply { mkdirs() }
        val place = Files.createTempDirectory(uploads.toPath(), "file").toFile()
        try {
            val file = File(place, clean)
            var size = 0L
            file.outputStream().use { out ->
                val part = ByteArray(1 shl 16)
                while (true) {
                    val read = exchange.requestBody.read(part)
                    if (read < 0) break
                    size += read
                    if (size > MAX_FILE) {
                        throw VideoException("$name is too large: up to ${MAX_FILE shr 20} MB")
                    }
                    out.write(part, 0, read)
                }
            }
            // The name says one thing and the content may be another
            val right = type == AssetType.FONT || Ffmpeg.probe(file).let {
                if (type == AssetType.SOUND) it.hasAudio else it.width > 0 && it.height > 0
            }
            if (!right) throw VideoException("$name is not a file of type ${type.label}")
            val clip = if (type == AssetType.CLIP) freeClip(id, "assets/$clean") else null
            val (outcome, changed) = folder.expecting(hash) {
                run("import", "video" to id, "file" to file.path, "clip" to clip)
            }
            return json(
                buildJsonObject {
                    put("text", outcome.text)
                    put("hash", changed)
                    put("type", type.label)
                    put("path", "assets/$clean")
                    clip?.let { put("clip", it) }
                },
            )
        } finally {
            place.deleteRecursively()
        }
    }

    /** The name of the file, or with a number when another clip already has it. */
    private fun freeClip(id: String, path: String): String {
        val clips =
            VideoJson.parse(folder.text(id))["clips"] as? JsonObject ?: JsonObject(emptyMap())
        val name = path.substringAfterLast('/').substringBeforeLast('.')
        return generateSequence(1) { it + 1 }.map { if (it == 1) name else "$name-$it" }.first {
            it !in clips || (clips[it] as? JsonObject)?.get("src") == JsonPrimitive(path)
        }
    }

    /** `{ "id": …, "hash": …, "text": … }`: undo and redo. */
    private fun restore(request: JsonObject): Reply {
        fun given(name: String) = request.string(name) ?: throw VideoException("$name is missing")
        val hash = folder.restore(given("id"), given("hash"), given("text"))
        return json(buildJsonObject { put("hash", hash) })
    }

    private fun JsonObject.string(name: String) =
        (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun program(path: String): Reply {
        val name = if (path == "/") "index.html" else path.removePrefix("/")
        if (".." in name) return text(404, "Not found")
        val body = javaClass.getResourceAsStream("/web/$name")?.use { it.readBytes() }
            ?: return text(404, "Not found")
        return Reply(200, type(name), body)
    }

    private fun file(file: File) = if (file.isFile) {
        Reply(200, type(file.name), file.readBytes())
    } else {
        text(404, "There is no ${file.name}")
    }

    private fun json(value: JsonObject) =
        Reply(200, "application/json; charset=utf-8", value.toString().toByteArray())

    private fun text(status: Int, text: String) =
        Reply(status, "text/plain; charset=utf-8", text.toByteArray())

    private fun type(name: String) = when (name.substringAfterLast('.').lowercase()) {
        "html" -> "text/html; charset=utf-8"
        "js", "mjs" -> "text/javascript; charset=utf-8"
        "css" -> "text/css; charset=utf-8"
        "wasm" -> "application/wasm"
        "wav" -> "audio/wav"
        "mp3" -> "audio/mpeg"
        "m4a", "mp4" -> "audio/mp4"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        else -> "application/octet-stream"
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        export.close()
        frames.close()
        server.stop(0)
        threads.shutdownNow()
    }

    private companion object {
        const val MAX_BODY = 4 * 1024 * 1024
        const val MAX_FILE = 512L * 1024 * 1024
        const val MAX_HEARD = 64

        /** Only a few sizes, so that a window that changes does not fill the disk. */
        val WIDTHS = listOf(360, 540, 720, 1080, 1440, 1920)

        fun width(query: Map<String, String>) = query["width"]?.toIntOrNull()
            ?.let { asked -> WIDTHS.firstOrNull { it >= asked } ?: WIDTHS.last() } ?: 540

        val CHANGES = setOf("/api/do", "/api/restore", "/api/import", "/api/export/cancel")

        /** They do not change a video: `create` and `duplicate` refuse a name already taken. */
        val PAGE_READ =
            setOf("list", "assets", "resources", "platforms", "check", "create", "duplicate")
        val PAGE_WRITE = setOf(
            "add-track",
            "add",
            "set",
            "reset",
            "format",
            "set-video",
            "remove",
        )
    }
}
