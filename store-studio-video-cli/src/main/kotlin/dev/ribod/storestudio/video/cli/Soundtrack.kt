package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.cli.sound.NotesSound
import dev.ribod.storestudio.video.model.AudioTrack
import dev.ribod.storestudio.video.model.NotesTrack
import dev.ribod.storestudio.video.model.Timeline
import dev.ribod.storestudio.video.model.VideoProject
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A file that is heard from [start] to [end], for the export and for the page. */
internal class Heard(
    val track: String,
    val file: File,
    val start: Double,
    val end: Double,
    val from: Double = 0.0,
    val volume: Double = 1.0,
    val fadeIn: Double = 0.0,
    val fadeOut: Double = 0.0,
)

/** Everything that sounds in one language. */
internal class Soundtrack(val sounds: List<Heard>) {
    /** The filter of [sound] and nothing else for the part between [from] and [to], or null. */
    fun filter(sound: Heard, from: Double, to: Double): String? {
        val start = max(sound.start, from)
        val length = min(sound.end, to) - start
        if (length <= 0) return null
        // Fades are placed on the whole item first, so a part sounds like it does in the video
        val whole = sound.end - sound.start
        val out = (whole - sound.fadeOut).coerceAtLeast(0.0)
        return listOfNotNull(
            "atrim=start=${sound.from.text()}:duration=${whole.text()}",
            "asetpts=PTS-STARTPTS",
            "aresample=48000",
            "aformat=channel_layouts=stereo",
            "volume=${sound.volume.text()}",
            "afade=t=in:d=${sound.fadeIn.text()}".takeIf { sound.fadeIn > 0 },
            "afade=t=out:st=${out.text()}:d=${sound.fadeOut.text()}".takeIf { sound.fadeOut > 0 },
            "atrim=start=${(start - sound.start).text()}:duration=${length.text()}",
            "asetpts=PTS-STARTPTS",
            "adelay=${((start - from) * 1000).roundToInt()}:all=1",
        ).joinToString(",")
    }

    private fun Double.text() = String.format(Locale.ROOT, "%.6f", this)

    companion object {
        /** With [failed] a sound that cannot be made is told and left out, for the preview. */
        fun of(
            folder: VideoFolder,
            project: VideoProject,
            locale: String,
            failed: ((String) -> Unit)? = null,
        ): Soundtrack {
            val timeline = Timeline(project, locale)
            fun made(sound: () -> Heard): Heard? = try {
                sound().also {
                    if (!Ffmpeg.probe(it.file).hasAudio) {
                        throw VideoException("${it.file} has no sound")
                    }
                }
            } catch (e: VideoException) {
                failed?.invoke(e.message.orEmpty()) ?: throw e
                null
            }
            val sounds = project.tracks.flatMap { track ->
                when (track) {
                    is AudioTrack -> track.items.map {
                        {
                            Heard(
                                track.id,
                                folder.asset(timeline.resolve(it.src)),
                                it.start,
                                it.end,
                                it.from,
                                it.volume,
                                it.fadeIn,
                                it.fadeOut,
                            )
                        }
                    }

                    is NotesTrack -> listOf {
                        val file = NotesSound.file(track, File(folder.build, "notes"))
                        val end = min(Ffmpeg.probe(file).duration, project.duration)
                        Heard(track.id, file, 0.0, end)
                    }

                    else -> emptyList()
                }.mapNotNull(::made)
            }
            return Soundtrack(sounds)
        }
    }
}
