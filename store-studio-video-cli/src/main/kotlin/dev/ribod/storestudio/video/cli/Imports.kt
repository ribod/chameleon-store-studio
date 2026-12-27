package dev.ribod.storestudio.video.cli

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.nio.file.Files

internal fun import(folder: VideoFolder, args: Args): Outcome {
    val id = args.text("video")
    val source = File(args.text("file"))
    if (!source.isFile) throw VideoException("There is no file $source")
    val clip = args.optional("clip")
    val info = clip?.let { Ffmpeg.probe(source) }
    if (info != null && !info.hasVideo) throw VideoException("$source has no video")
    folder.unchanged(id) // the video has to exist, as expected, before anything is copied
    val path = "assets/" + source.name.replace(Regex("[^A-Za-z0-9._-]"), "-")
    val target = folder.asset(path)
    if (target.exists() && Files.mismatch(target.toPath(), source.toPath()) >= 0) {
        throw VideoException("There is already a different $path. Rename the file first.")
    }
    if (!target.exists()) {
        target.parentFile.mkdirs()
        source.copyTo(target)
    }
    if (clip == null || info == null) return Outcome("Copied to $path")
    folder.edit(id) { tree ->
        val clips = tree["clips"] as? JsonObject ?: JsonObject(emptyMap())
        val known = clips[clip] as? JsonObject ?: JsonObject(emptyMap())
        val src = localized(known["src"], args.optional("locale"), JsonPrimitive(path))
        tree.withClip(clip, JsonObject(mapOf("src" to src) + (known - "src")))
    }
    return Outcome(
        "Copied to $path as the clip \"$clip\": ${info.width}x${info.height}, ${info.duration} s",
    )
}

/** Saves a mark or a zone of a clip. */
internal fun nameInClip(
    folder: VideoFolder,
    args: Args,
    group: String,
    value: JsonElement,
): Outcome {
    val clip = args.text("clip")
    val name = args.text("name")
    folder.edit(args.text("video")) { tree ->
        val known = (tree["clips"] as? JsonObject)?.get(clip) as? JsonObject
            ?: throw VideoException("There is no clip \"$clip\"")
        val names = known[group] as? JsonObject ?: JsonObject(emptyMap())
        val saved = localized(names[name], args.optional("locale"), value)
        tree.withClip(clip, JsonObject(known + (group to JsonObject(names + (name to saved)))))
    }
    return Outcome("Saved \"$name\" in the clip \"$clip\"")
}

/** One value for everybody, or [value] only for [locale] next to the ones of other languages. */
private fun localized(known: JsonElement?, locale: String?, value: JsonElement): JsonElement =
    if (locale == null) value else JsonObject((known as? JsonObject).orEmpty() + (locale to value))

private fun JsonObject.withClip(name: String, clip: JsonObject): JsonObject {
    val clips = JsonObject((this["clips"] as? JsonObject).orEmpty() + (name to clip))
    if ("clips" in this) return JsonObject(this + ("clips" to clips))
    // New clips go before the tracks, where people look for them
    val tracks = this["tracks"] ?: JsonArray(emptyList())
    return JsonObject((this - "tracks") + ("clips" to clips) + ("tracks" to tracks))
}
