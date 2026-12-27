package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.cli.sound.NotesSound
import dev.ribod.storestudio.video.engine.FrameRenderer
import dev.ribod.storestudio.video.model.NotesTrack
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.awt.image.BufferedImage
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageIO

private val TYPES = listOf("media", "text", "shape", "effect", "notes")

internal val SAMPLE = Operation(
    "sample",
    "Draws how an element would look without putting it in a video: one instant, or several side " +
        "by side to see how it moves. Of notes, it makes a WAV to listen to.",
    listOf(
        Param("type", "The type of track: ${TYPES.joinToString()}", required = true),
        Param("item", "The element, without id, start and end", Kind.OBJECT, required = true),
        Param("track", "Fields of its track, such as the instrument of the notes", Kind.OBJECT),
        Param("font", "The font of a text: a file of assets/ or one of the app"),
        Param("frames", "How many instants, 1 by default", Kind.NUMBER),
        Param("seconds", "How long the element lasts, 2 by default", Kind.NUMBER),
        Param("width", "Pixels of each instant, 240 by default", Kind.NUMBER),
    ),
) { folder, args ->
    val made = sample(folder, args)
    Outcome(made.absolutePath, picture = made.takeIf { it.extension == "png" })
}

/** Kept in `build/` until what is asked, or a file it uses, changes. */
private fun sample(folder: VideoFolder, args: Args): File {
    val type = args.text("type")
    if (type !in TYPES) throw VideoException("--type is ${TYPES.joinToString()}")
    val count = (args.number("frames") ?: 1.0).toInt().coerceIn(1, 24)
    val seconds = (args.number("seconds") ?: 2.0).coerceIn(0.1, 10.0)
    val width = (args.number("width") ?: 240.0).toInt().coerceIn(32, 640) / 2 * 2
    val video = folder.openText(
        video(
            JsonObject(
                (if (args.has("track")) args.objectOf("track") else emptyMap()) +
                    mapOf("id" to JsonPrimitive("track"), "type" to JsonPrimitive(type)),
            ),
            args.objectOf("item"),
            args.optional("font"),
            seconds,
        ),
        format = null,
    )
    folder.check(video).filter { it.error }.takeIf { it.isNotEmpty() }?.let {
        throw VideoException(it.joinToString("\n", transform = VideoFolder::line))
    }
    val project = video.project
    (project.tracks.single() as? NotesTrack)?.let {
        return NotesSound.file(it, File(folder.build, "notes"))
    }
    val stamps = folder.files(project).map { folder.asset(it.second) }
        .joinToString { "$it ${it.length()} ${it.lastModified()}" }
    val name = VideoFolder.hash("$project $stamps $count $width")
    val out = File(folder.build, "thumbnails/$name.png")
    if (out.isFile) return out
    out.parentFile.mkdirs()
    val part = File.createTempFile("sample", ".png", out.parentFile)
    try {
        FileAssets(folder, project).use { assets ->
            FrameRenderer(
                project,
                "en",
                assets,
                width,
                transparent = true,
                fast = true,
            ).use { renderer ->
                val (w, h) = width to renderer.height
                val strip = BufferedImage(w * count, h, BufferedImage.TYPE_INT_ARGB_PRE)
                repeat(count) { i ->
                    // One alone shows the middle; several go from the start to the end
                    val at = if (count == 1) seconds / 2 else (seconds - 0.001) * i / (count - 1)
                    // A PNG of each one would take ten times longer than drawing them
                    val pixels = IntArray(w * h)
                    ByteBuffer.wrap(renderer.pixels(at)).order(ByteOrder.LITTLE_ENDIAN)
                        .asIntBuffer().get(pixels)
                    strip.raster.setDataElements(w * i, 0, w, h, pixels)
                }
                ImageIO.write(strip, "png", part)
            }
        }
        part.replace(out)
    } finally {
        part.delete()
    }
    return out
}

private fun video(track: JsonObject, item: JsonObject, font: String?, seconds: Double) =
    buildJsonObject {
        put("schemaVersion", 1)
        put("id", "sample")
        put("size", "480x270")
        put("duration", seconds)
        putJsonArray("locales") { add("en") }
        font?.let { put("font", it) }
        putJsonArray("tracks") {
            val whole = mapOf(
                "id" to JsonPrimitive("item"),
                "start" to JsonPrimitive(0),
                "end" to JsonPrimitive(seconds),
            )
            add(JsonObject(track + ("items" to buildJsonArray { add(JsonObject(item + whole)) })))
        }
    }.toString()
