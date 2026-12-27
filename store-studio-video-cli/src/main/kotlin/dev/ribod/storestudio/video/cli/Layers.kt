package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.model.AudioTrack
import dev.ribod.storestudio.video.model.DeviceTrack
import dev.ribod.storestudio.video.model.LiftTrack
import dev.ribod.storestudio.video.model.NotesTrack
import dev.ribod.storestudio.video.model.TapTrack
import dev.ribod.storestudio.video.model.Track
import dev.ribod.storestudio.video.model.VideoProject
import java.io.File

/**
 * Exports a video in pieces, to finish it in CapCut, DaVinci Resolve, Premiere or Final Cut. They
 * all start at zero and last the same: one over another, in the order of their numbers, they are
 * the whole video.
 */
internal fun layers(
    folder: VideoFolder,
    project: VideoProject,
    locale: String,
    target: File,
    workers: Int,
    from: Double,
    to: Double,
    progress: (label: String, done: Int, total: Int) -> Unit,
): List<File> {
    val seen = project.tracks.filterNot { it is AudioTrack || it is NotesTrack }
    val devices = seen.filterIsInstance<DeviceTrack>()

    /** Taps and raised pieces are drawn on a device, so they go with it. */
    fun owner(track: Track): Track = when (track) {
        is LiftTrack -> devices.firstOrNull { it.id == track.device } ?: devices.first()
        is TapTrack -> devices.firstOrNull { it.id == track.device } ?: devices.first()
        else -> track
    }
    target.mkdirs()
    // Pieces of an earlier version of the video would be mixed with these
    target.listFiles().orEmpty().filter { PIECE.matches(it.name) }.forEach(File::delete)
    val pictures = seen.groupBy(::owner).entries.mapIndexed { i, (first, tracks) ->
        val alone = project.copy(tracks = tracks)
        val out = File(target, "%02d-%s.mov".format(i + 1, first.id))
        Exporter(folder, alone, workers, transparent = true).export(locale, out, from, to) {
                done,
                total,
            ->
            progress("$locale ${first.id}", done, total)
        }
    }
    val sound = Soundtrack.of(folder, project, locale)
    val sounds = sound.sounds.groupBy { it.track }.mapNotNull { (track, items) ->
        // A part may have nothing of this track
        val filters = items.mapNotNull { item ->
            sound.filter(item, from, to)?.let { item to it }
        }.ifEmpty { return@mapNotNull null }
        File(target, "sound-$track.wav").also { out ->
            Ffmpeg.run(
                listOf(Ffmpeg.ffmpeg, "-v", "error", "-nostats", "-y") +
                    filters.flatMap { (item, _) -> listOf("-i", item.file.path) } +
                    listOf(
                        "-filter_complex",
                        Exporter.mix(filters.map { it.second }, to - from, first = 0),
                        "-map",
                        "[a]",
                        "-c:a",
                        "pcm_s16le",
                        out.path,
                    ),
            )
        }
    }
    return pictures + sounds
}

private val PIECE = Regex("""\d\d-.+\.mov|sound-.+\.wav""")
