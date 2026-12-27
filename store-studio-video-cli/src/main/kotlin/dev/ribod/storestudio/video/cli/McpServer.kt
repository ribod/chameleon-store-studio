package dev.ribod.storestudio.video.cli

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.InputStream
import java.io.PrintStream
import java.util.Base64

/** The same operations as the commands, for AI agents: MCP over standard input and output. */
class McpServer(private val folder: VideoFolder, private val version: String) : AutoCloseable {
    private var preview: PreviewServer? = null
    private var shutdownHook: Thread? = null

    fun serve(input: InputStream, output: PrintStream) {
        try {
            input.bufferedReader().forEachLine { line ->
                if (line.isNotBlank()) answer(line)?.let { output.println(it) }
                output.flush()
            }
        } finally {
            close()
        }
    }

    internal fun answer(line: String): JsonObject? {
        val request = try {
            Json.parseToJsonElement(line) as? JsonObject
        } catch (_: SerializationException) {
            null
        } ?: return error(JsonNull, -32700, "Not valid JSON")
        val id = request["id"] ?: return null // notifications have no answer
        val params = request["params"] as? JsonObject ?: JsonObject(emptyMap())
        return when (val method = (request["method"] as? JsonPrimitive)?.content) {
            "initialize" -> result(id, hello(params))
            "ping" -> result(id, JsonObject(emptyMap()))
            "tools/list" -> result(id, tools())
            "tools/call" -> call(id, params)
            else -> error(id, -32601, "Unknown method $method")
        }
    }

    private fun hello(params: JsonObject) = buildJsonObject {
        put("protocolVersion", params["protocolVersion"] ?: JsonPrimitive("2025-06-18"))
        putJsonObject("capabilities") { putJsonObject("tools") {} }
        putJsonObject("serverInfo") {
            put("name", "chameleon")
            put("version", version)
        }
        put(
            "instructions",
            "Promotional videos of an app, one JSON file each. Read one with show, " +
                "change it with add, set, move and remove, look at it with frame or sheet, " +
                "and export it with render.",
        )
    }

    private fun tools() = buildJsonObject {
        putJsonArray("tools") {
            OPERATIONS.forEach { operation ->
                addJsonObject {
                    put("name", operation.name)
                    put("description", operation.description)
                    putJsonObject("inputSchema") {
                        put("type", "object")
                        putJsonObject("properties") {
                            operation.params.forEach { param ->
                                putJsonObject(param.name) {
                                    put("type", param.kind.json)
                                    put("description", param.description)
                                }
                            }
                        }
                        putJsonArray("required") {
                            operation.params.filter { it.required }.forEach { add(it.name) }
                        }
                    }
                }
            }
        }
    }

    private fun call(id: JsonElement, params: JsonObject): JsonObject {
        val name = (params["name"] as? JsonPrimitive)?.content
        val operation = OPERATIONS.firstOrNull { it.name == name }
            ?: return error(id, -32602, "Unknown tool $name")
        val values = (params["arguments"] as? JsonObject).orEmpty().filterValues { it !is JsonNull }
        val outcome = try {
            val args = Args.of(operation, values)
            if (operation.name == "preview") preview(args) else operation.run(folder, args)
        } catch (e: VideoException) {
            return result(id, content(e.message.orEmpty(), failed = true))
        } catch (e: Exception) {
            return result(id, content("${e::class.simpleName}: ${e.message}", failed = true))
        }
        return result(id, content(outcome.text, picture = outcome.picture?.readBytes()))
    }

    @Synchronized
    private fun preview(args: Args): Outcome {
        val video = args.text("video")
        folder.load(video)
        val running = preview ?: PreviewServer(folder, args.number("port")?.toInt() ?: 0).also {
            preview = it
            shutdownHook = Thread(it::close).also(Runtime.getRuntime()::addShutdownHook)
        }
        return Outcome(running.url(video), keepsRunning = true)
    }

    @Synchronized
    override fun close() {
        preview?.close()
        preview = null
        shutdownHook?.let { runCatching { Runtime.getRuntime().removeShutdownHook(it) } }
        shutdownHook = null
    }

    private fun content(text: String, failed: Boolean = false, picture: ByteArray? = null) =
        buildJsonObject {
            putJsonArray("content") {
                addJsonObject {
                    put("type", "text")
                    put("text", text)
                }
                if (picture != null) {
                    addJsonObject {
                        put("type", "image")
                        put("mimeType", "image/png")
                        put("data", Base64.getEncoder().encodeToString(picture))
                    }
                }
            }
            put("isError", failed)
        }

    private fun result(id: JsonElement, result: JsonObject) = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        put("result", result)
    }

    private fun error(id: JsonElement, code: Int, message: String) = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        putJsonObject("error") {
            put("code", code)
            put("message", message)
        }
    }
}
