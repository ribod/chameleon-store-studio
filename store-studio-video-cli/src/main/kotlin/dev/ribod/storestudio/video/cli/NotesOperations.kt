package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.cli.sound.MidiFile
import dev.ribod.storestudio.video.cli.sound.MidiPart
import dev.ribod.storestudio.video.cli.sound.MidiSong
import dev.ribod.storestudio.video.model.Instrument
import dev.ribod.storestudio.video.model.Note
import dev.ribod.storestudio.video.model.NotesTrack
import dev.ribod.storestudio.video.model.played
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.math.RoundingMode
import kotlin.math.ceil

private val VIDEO = Param("video", "Name of the video, without .video.json", required = true)

internal val NOTES_OPERATIONS: List<Operation> = listOf(
    Operation(
        "import-midi",
        "Adds the music of a MIDI file as notes tracks, one for each channel.",
        listOf(
            VIDEO,
            Param("file", "The .mid file", required = true),
            Param("start", "Second where the music begins, 0 by default", Kind.NUMBER),
            Param("prefix", "Start of the ids of the new tracks, midi by default"),
        ),
        ::importMidi,
    ),
    Operation(
        "export-midi",
        "Writes the notes of a video to a MIDI file, with loops and transpositions applied.",
        listOf(
            VIDEO,
            Param("track", "Only this notes track"),
            Param("out", "The .mid file, build/store/videos/<video>.mid by default"),
        ),
        ::exportMidi,
    ),
)

private fun importMidi(folder: VideoFolder, args: Args): Outcome {
    val id = args.text("video")
    val source = File(args.text("file"))
    if (!source.isFile) throw VideoException("There is no file $source")
    val song = MidiFile.read(source.readBytes())
    if (song.parts.isEmpty()) throw VideoException("$source has no notes")
    val start = args.number("start") ?: 0.0
    val duration = folder.open(id).project.duration
    if (start < 0 || start >= duration) {
        throw VideoException("--start must be inside the $duration s of the video")
    }
    val prefix = args.optional("prefix") ?: "midi"
    val said = mutableListOf<String>()
    val tracks = song.parts.map { part ->
        val name = "$prefix-${part.channel + 1}"
        val last = part.notes.maxOf { it.beat + it.length }
        val end = ceil((start + last * 60 / song.tempo) * 1000 - 1e-6) / 1000
        said += "Added $name: ${part.instrument.name.lowercase()}, ${part.notes.size} notes"
        if (end > duration) said += "$name is cut at the end of the video ($end s of $duration s)"
        track(name, part, song.tempo, start, minOf(end, duration))
    }
    folder.edit(id) { tree ->
        val before = (tree["tracks"] as? JsonArray).orEmpty()
        JsonObject(tree + ("tracks" to JsonArray(before + tracks)))
    }
    if (song.tempoChanges > 0) {
        said += "The file changes tempo ${song.tempoChanges} times; only the first one, " +
            "${song.tempo}, is used"
    }
    return Outcome(said.joinToString("\n"))
}

private fun track(
    id: String,
    part: MidiPart,
    tempo: Double,
    start: Double,
    end: Double,
): JsonObject {
    val drums = part.instrument == Instrument.DRUMS
    val notes = part.notes.map {
        val pitch = if (drums) Note.drumName(it.pitch) else pitchName(it.pitch)
        JsonPrimitive("${short(it.beat, 4)} $pitch ${short(it.length, 4)} ${short(it.velocity, 2)}")
    }
    val item = JsonObject(
        mapOf(
            "id" to JsonPrimitive("$id-notes"),
            "start" to seconds(start),
            "end" to seconds(end),
            "notes" to JsonArray(notes),
        ),
    )
    return JsonObject(
        mapOf(
            "id" to JsonPrimitive(id),
            "type" to JsonPrimitive("notes"),
            "tempo" to seconds(tempo),
            "instrument" to JsonPrimitive(part.instrument.name.lowercase()),
            "items" to JsonArray(listOf(item)),
        ),
    )
}

private val NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

private fun pitchName(pitch: Int) = "${NAMES[pitch % 12]}${pitch / 12 - 1}"

private fun short(value: Double, decimals: Int) = value.toBigDecimal()
    .setScale(decimals, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

private fun exportMidi(folder: VideoFolder, args: Args): Outcome {
    val project = folder.load(args.text("video"))
    val asked = args.optional("track")
    val tracks = project.tracks.filterIsInstance<NotesTrack>()
        .filter { asked == null || it.id == asked }
    if (tracks.isEmpty()) {
        throw VideoException(
            asked?.let { "There is no notes track \"$it\"" } ?: "The video has no notes tracks",
        )
    }
    // A file has one tempo here: seconds are kept, so tracks at other tempos still sound the same
    val tempo = tracks.first().tempo
    val parts = tracks.mapIndexed { i, track ->
        val drums = track.instrument == Instrument.DRUMS
        val notes = track.items.flatMap { it.played(track.tempo, drums) }.map {
            val beat = it.start * tempo / 60
            Note(beat, it.pitch, (it.end - it.start) * tempo / 60, it.velocity)
        }
        MidiPart(i, track.instrument, notes, track.id)
    }
    val out = args.optional("out")?.let(::File) ?: File(folder.build, "${project.id}.mid")
    val bytes = MidiFile.write(MidiSong(tempo, parts))
    out.absoluteFile.parentFile.mkdirs()
    out.writeBytes(bytes)
    return Outcome(out.absolutePath)
}
