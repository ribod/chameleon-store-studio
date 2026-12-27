package dev.ribod.storestudio.video.cli

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.concurrent.thread

private class Cancelled : RuntimeException()

/** The export the page asked for: one at a time, in the background, with the `render` code. */
internal class ExportJob(private val folder: VideoFolder) : AutoCloseable {
    private var worker: Thread? = null

    @Volatile
    private var cancelled = false
    private var status = "idle"
    private var label = ""
    private var done = 0
    private var total = 0
    private var error = ""
    private val files = mutableListOf<String>()

    /** The video, its `locales` and, if they are wanted, the other values of `render`. */
    @Synchronized
    fun start(request: JsonObject): JsonObject {
        if (worker?.isAlive == true) throw VideoException("There is an export running")
        val render = OPERATIONS.single { it.name == "render" }
        fun value(name: String) = (request[name] as? JsonPrimitive)?.content?.ifEmpty { null }
        val shared = listOfNotNull(
            value("video")?.let { "video" to it },
            value("format")?.let { "format" to it },
            value("platform")?.let { "for" to it },
            value("from")?.let { "from" to it },
            value("to")?.let { "to" to it },
            value("layers")?.let { "layers" to it },
        ).associate { (name, it) -> name to JsonPrimitive(it) }
        // No language means all of them
        val locales = (request["locales"] as? JsonArray).orEmpty().ifEmpty { listOf(null) }
        val jobs = locales.map { locale ->
            val one = locale?.let { mapOf("locale" to it) }.orEmpty()
            Args.of(render, shared + one)
        }
        cancelled = false
        status = "running"
        label = ""
        done = 0
        total = 0
        error = ""
        files.clear()
        worker = thread(name = "chameleon-export", isDaemon = true) { run(jobs) }
        return state()
    }

    private fun run(jobs: List<Args>) {
        try {
            jobs.forEach { args ->
                val made = renderVideo(folder, args) { name, frame, frames ->
                    if (cancelled) throw Cancelled()
                    synchronized(this) {
                        label = name
                        done = frame
                        total = frames
                    }
                }
                synchronized(this) { files += made }
            }
            finish("done")
        } catch (_: Cancelled) {
            finish("cancelled")
        } catch (e: VideoException) {
            finish("failed", e.message.orEmpty())
        } catch (_: OutOfMemoryError) {
            finish("failed", "There is not enough memory. Raise videos.maxHeapSize")
        } catch (e: Exception) {
            finish("failed", "${e::class.simpleName}: ${e.message}")
        }
    }

    @Synchronized
    private fun finish(end: String, message: String = "") {
        status = end
        error = message
    }

    fun cancel(): JsonObject {
        cancelled = true
        return state()
    }

    @Synchronized
    fun state(): JsonObject = buildJsonObject {
        put("status", status)
        put("label", label)
        put("done", done)
        put("total", total)
        put("error", error)
        putJsonArray("files") { files.forEach { add(JsonPrimitive(it)) } }
    }

    /** Waits for the worker, so the unfinished file is gone before the program is. */
    override fun close() {
        cancelled = true
        worker?.join(WAIT)
    }

    private companion object {
        const val WAIT = 5_000L
    }
}
