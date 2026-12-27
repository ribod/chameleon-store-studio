package dev.ribod.storestudio.video.cli.sound

import dev.ribod.storestudio.video.cli.VideoException
import dev.ribod.storestudio.video.cli.VideoFolder
import dev.ribod.storestudio.video.model.Instrument
import dev.ribod.storestudio.video.model.NotesTrack
import dev.ribod.storestudio.video.model.played
import java.io.File
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Change it whenever the same track would sound different. */
private const val VERSION = 1
private const val MASTER = 0.8
private const val TAIL = 2.0
private const val LONGEST = 610.0

/** Plays a notes track into a stereo WAV that starts at second 0 of the video. */
internal object NotesSound {
    /** The WAV of [track] inside [folder]; it is made only when it is not there yet. */
    fun file(track: NotesTrack, folder: File): File {
        val name = VideoFolder.hash("$VERSION $track")
        val file = File(folder, "notes-$name.wav")
        if (file.isFile) return file
        val (left, right) = render(track)
        folder.mkdirs()
        writeWav(file, left, right)
        return file
    }

    private fun render(track: NotesTrack): Pair<FloatArray, FloatArray> {
        val end = track.items.maxOfOrNull { it.end } ?: 0.0
        if (!(end <= LONGEST)) throw VideoException("${track.id} is longer than $LONGEST s")
        val room = track.reverb.coerceIn(0.0, 1.0)
        val length = maxOf(1, frames(end))
        val left = FloatArray(length + if (room > 0) frames(TAIL) else 0)
        val right = FloatArray(left.size)
        val drums = track.instrument == Instrument.DRUMS
        val notes = track.items.flatMap { it.played(track.tempo, drums) }
        // A drum hit is made once and repeated, like in a drum machine
        val hits = HashMap<Pair<Int, Double>, Sound>()
        notes.forEachIndexed { i, note ->
            if (note.velocity <= 0) return@forEachIndexed
            fun make(seed: Long) = instrument(
                track.instrument,
                note.pitch,
                note.end - note.start,
                note.velocity,
                Random(seed),
            )
            val sound = if (drums) {
                hits.getOrPut(note.pitch to note.velocity) { make(note.pitch.toLong()) }
            } else {
                make(i * 31L + note.pitch)
            }
            add(sound, note.start, track.volume, left, right)
        }
        if (room > 0) {
            val wetLeft = reverb(left.copyOf().times(room), 0)
            val wetRight = reverb(right.copyOf().times(room), 25)
            for (i in left.indices) {
                left[i] += wetLeft[i] * 2.25f
                right[i] += wetRight[i] * 2.25f
            }
        }
        // Constant power: the middle leaves both sides as they are
        val angle = (track.pan.coerceIn(-1.0, 1.0) + 1) * PI / 4
        left.times(cos(angle) * sqrt(2.0))
        right.times(sin(angle) * sqrt(2.0))
        limit(left, right)
        // The tail is kept only while it can be heard
        var last = left.size
        while (last > length && abs(left[last - 1]) < 0.001 && abs(right[last - 1]) < 0.001) last--
        return left.copyOf(last).fadeOut(0.005) to right.copyOf(last).fadeOut(0.005)
    }

    private fun add(
        sound: Sound,
        start: Double,
        volume: Double,
        left: FloatArray,
        right: FloatArray,
    ) {
        val from = (start * RATE).roundToInt()
        val gain = (MASTER * volume).toFloat()
        for (i in maxOf(0, -from) until minOf(sound.left.size, left.size - from)) {
            left[from + i] += sound.left[i] * gain
            right[from + i] += sound.right[i] * gain
        }
    }
}
