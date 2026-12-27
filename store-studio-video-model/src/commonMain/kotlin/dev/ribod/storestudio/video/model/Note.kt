package dev.ribod.storestudio.video.model

import kotlin.math.abs

/** One written note. [beat] and [length] are in beats, [pitch] is a MIDI number (A4 is 69). */
public data class Note(
    val beat: Double,
    val pitch: Int,
    val length: Double,
    val velocity: Double = DEFAULT_VELOCITY,
) {
    public companion object {
        public const val DEFAULT_VELOCITY: Double = 0.8

        /** General MIDI numbers of the pitches a drum track can name. */
        public val DRUMS: Map<String, Int> = mapOf(
            "kick" to 36,
            "snare" to 38,
            "clap" to 39,
            "hat" to 42,
            "open-hat" to 46,
            "shaker" to 70,
            "tom" to 45,
            "crash" to 49,
        )

        /** The drum of [DRUMS] that sounds closest to a General MIDI drum number. */
        public fun drumName(pitch: Int): String = when (pitch) {
            35, 36 -> "kick"
            37, 38, 40 -> "snare"
            39 -> "clap"
            42, 44 -> "hat"
            46 -> "open-hat"
            41, 43, 45, 47, 48, 50 -> "tom"
            49, 51, 52, 53, 55, 57, 59 -> "crash"
            else -> "shaker"
        }

        /**
         * Reads `"beat pitch length velocity"`; the velocity can be left out. A pitch is a
         * number or a name like `C4`, `F#3` or `Bb2`; with [drums], a number or a name of [DRUMS].
         *
         * @throws IllegalArgumentException with the reason.
         */
        public fun parse(text: String, drums: Boolean = false): Note {
            val parts = text.trim().split(Regex("\\s+"))
            require(parts.size in 3..4) { "write \"beat pitch length velocity\"" }
            val beat = parts[0].toDoubleOrNull()
            require(beat != null && beat >= 0 && beat.isFinite()) { "the beat must be 0 or more" }
            val length = parts[2].toDoubleOrNull()
            require(length != null && length > 0 && length.isFinite()) {
                "the length must be more than 0"
            }
            val velocity = if (parts.size < 4) DEFAULT_VELOCITY else parts[3].toDoubleOrNull()
            require(velocity != null && velocity in 0.0..1.0) { "the velocity goes from 0 to 1" }
            return Note(beat, pitch(parts[1], drums), length, velocity)
        }

        private fun pitch(text: String, drums: Boolean): Int {
            text.toIntOrNull()?.let {
                require(it in 0..127) { "a pitch number goes from 0 to 127" }
                return it
            }
            if (drums) {
                return requireNotNull(DRUMS[text]) { "drums are ${DRUMS.keys.joinToString()}" }
            }
            val match = requireNotNull(NAME.matchEntire(text)) { "\"$text\" is not a pitch" }
            val (letter, sign, octave) = match.destructured
            val semitone = SEMITONES.getValue(letter.uppercase()) +
                when (sign) {
                    "#" -> 1
                    "b" -> -1
                    else -> 0
                }
            val pitch = (octave.toInt() + 1) * 12 + semitone
            require(pitch in 0..127) { "\"$text\" is out of range" }
            return pitch
        }

        private val NAME = Regex("([A-Ga-g])([#b]?)(-1|[0-9])")
        private val SEMITONES =
            mapOf("C" to 0, "D" to 2, "E" to 4, "F" to 5, "G" to 7, "A" to 9, "B" to 11)
    }
}

/** A note ready to be heard, in seconds from the start of the video. */
public data class PlayedNote(
    val start: Double,
    val end: Double,
    val pitch: Int,
    val velocity: Double,
)

/** The shortest [NotesItem.loop] that is followed, in beats. */
internal const val MIN_LOOP = 0.0625

/**
 * The notes of the item at [tempo], repeated and transposed, in order and cut at its end.
 * Notes that cannot be read are left out; `check` says which. Drums are never transposed.
 */
public fun NotesItem.played(tempo: Double, drums: Boolean = false): List<PlayedNote> {
    val notes = notes.mapNotNull { runCatching { Note.parse(it, drums) }.getOrNull() }
    val second = 60 / abs(tempo).coerceAtLeast(1.0)
    val every = loop?.takeIf { it >= MIN_LOOP }
    val out = mutableListOf<PlayedNote>()
    var turn = 0
    do {
        val offset = turn * (every ?: 0.0)
        notes.forEach {
            val from = start + (offset + it.beat) * second
            if (from < end - EPSILON) {
                val pitch = if (drums) it.pitch else (it.pitch + transpose).coerceIn(0, 127)
                val to = minOf(end, from + it.length * second)
                out += PlayedNote(from, to, pitch, it.velocity)
            }
        }
        turn++
    } while (every != null && notes.isNotEmpty() && start + turn * every * second < end - EPSILON)
    return out.sortedBy { it.start }
}

private const val EPSILON = 1e-6
