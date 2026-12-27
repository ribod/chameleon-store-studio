package dev.ribod.storestudio.video.cli.sound

import dev.ribod.storestudio.video.cli.VideoException
import dev.ribod.storestudio.video.model.Instrument
import dev.ribod.storestudio.video.model.Note
import java.io.ByteArrayOutputStream
import javax.sound.midi.MetaMessage
import javax.sound.midi.MidiEvent
import javax.sound.midi.MidiSystem
import javax.sound.midi.Sequence
import javax.sound.midi.ShortMessage
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** The notes of one channel. Beats count from the start of the file. */
internal data class MidiPart(
    val channel: Int,
    val instrument: Instrument,
    val notes: List<Note>,
    val name: String = "",
)

/** [tempoChanges] counts the other tempos of a file that was read: only the first one is kept. */
internal data class MidiSong(
    val tempo: Double,
    val parts: List<MidiPart>,
    val tempoChanges: Int = 0,
)

/** Standard MIDI files, read and written with the classes of the JDK. */
internal object MidiFile {
    private const val PPQ = 480
    private const val DRUM_CHANNEL = 9
    private const val TEMPO = 0x51
    private const val NAME = 0x03
    private const val LARGEST = 2_000_000

    /** The General MIDI program written for each instrument. */
    private val PROGRAMS = mapOf(
        Instrument.PIANO to 0,
        Instrument.MANDOLIN to 25,
        Instrument.BASS to 33,
        Instrument.BRASS to 61,
        Instrument.STRINGS to 48,
        Instrument.PAD to 89,
        Instrument.BELL to 14,
        Instrument.LEAD to 80,
    )

    private fun instrumentOf(program: Int) = when (program) {
        in 0..7 -> Instrument.PIANO
        in 8..15, in 112..119 -> Instrument.BELL
        in 24..31, in 104..111 -> Instrument.MANDOLIN
        in 32..39 -> Instrument.BASS
        in 40..51 -> Instrument.STRINGS
        in 56..63 -> Instrument.BRASS
        in 64..87 -> Instrument.LEAD
        else -> Instrument.PAD
    }

    fun read(bytes: ByteArray): MidiSong {
        if (bytes.size > LARGEST) throw VideoException("The MIDI file is larger than 2 MB")
        val sequence = try {
            MidiSystem.getSequence(bytes.inputStream())
        } catch (e: Exception) {
            // A damaged file can fail in many ways inside the JDK
            throw VideoException("It is not a MIDI file: ${e.message ?: e.javaClass.simpleName}")
        }
        if (sequence.divisionType != Sequence.PPQ || sequence.resolution <= 0) {
            throw VideoException("Only MIDI files that count in beats can be read")
        }
        val beat = sequence.resolution.toDouble()
        val notes = sortedMapOf<Int, MutableList<Note>>()
        val programs = HashMap<Int, Int>()
        val tempos = mutableListOf<Pair<Long, Int>>()
        for (track in sequence.tracks) {
            val open = HashMap<Pair<Int, Int>, ArrayDeque<Pair<Long, Int>>>()
            fun close(key: Pair<Int, Int>, on: Pair<Long, Int>, tick: Long) {
                notes.getOrPut(key.first) { mutableListOf() } += Note(
                    beat = on.first / beat,
                    pitch = key.second,
                    length = maxOf(1L, tick - on.first) / beat,
                    velocity = on.second / 127.0,
                )
            }
            for (i in 0 until track.size()) {
                val event = track.get(i)
                val message = event.message
                if (message is MetaMessage && message.type == TEMPO && message.data.size == 3) {
                    val micros = message.data.fold(0) { sum, byte ->
                        sum * 256 +
                            (byte.toInt() and 255)
                    }
                    if (micros > 0) tempos += event.tick to micros
                }
                if (message !is ShortMessage) continue
                val key = message.channel to message.data1
                when {
                    message.command == ShortMessage.PROGRAM_CHANGE ->
                        programs.putIfAbsent(message.channel, message.data1)

                    message.command == ShortMessage.NOTE_ON && message.data2 > 0 ->
                        open.getOrPut(key) { ArrayDeque() } += event.tick to message.data2

                    message.command == ShortMessage.NOTE_ON ||
                        message.command == ShortMessage.NOTE_OFF ->
                        open[key]?.removeFirstOrNull()?.let { close(key, it, event.tick) }
                }
            }
            // A note that is never released lasts until the end
            open.forEach { (key, left) -> left.forEach { close(key, it, track.ticks()) } }
        }
        val ordered = tempos.sortedBy { it.first }.map { it.second }
        val first = ordered.firstOrNull() ?: 500_000
        val parts = notes.map { (channel, found) ->
            val instrument = if (channel == DRUM_CHANNEL) {
                Instrument.DRUMS
            } else {
                instrumentOf(programs[channel] ?: 0)
            }
            MidiPart(channel, instrument, found.sortedWith(compareBy({ it.beat }, { it.pitch })))
        }
        return MidiSong(
            tempo = (60_000_000.0 / first * 1000).roundToInt() / 1000.0,
            parts = parts,
            tempoChanges = ordered.count { it != first },
        )
    }

    /** The channels of [song] are not used: each melodic part gets its own and drums get 10. */
    fun write(song: MidiSong): ByteArray {
        val sequence = Sequence(Sequence.PPQ, PPQ)
        val micros = (60_000_000 / song.tempo).roundToInt()
        val data = byteArrayOf((micros shr 16).toByte(), (micros shr 8).toByte(), micros.toByte())
        sequence.createTrack().add(MidiEvent(MetaMessage(TEMPO, data, data.size), 0))
        val free = ((0..15) - DRUM_CHANNEL).iterator()
        for (part in song.parts) {
            val drums = part.instrument == Instrument.DRUMS
            if (!drums && !free.hasNext()) {
                throw VideoException("A MIDI file holds at most 15 tracks that are not drums")
            }
            val channel = if (drums) DRUM_CHANNEL else free.next()
            val track = sequence.createTrack()
            val name = part.name.toByteArray()
            track.add(MidiEvent(MetaMessage(NAME, name, name.size), 0))
            fun add(tick: Long, command: Int, one: Int, two: Int) =
                track.add(MidiEvent(ShortMessage(command, channel, one, two), tick))
            PROGRAMS[part.instrument]?.let { add(0, ShortMessage.PROGRAM_CHANGE, it, 0) }
            part.notes.filter { it.velocity > 0 }.flatMap {
                val on = (it.beat * PPQ).roundToLong()
                val off = maxOf(on + 1, ((it.beat + it.length) * PPQ).roundToLong())
                val velocity = (it.velocity * 127).roundToInt().coerceIn(1, 127)
                listOf(Triple(on, velocity, it.pitch), Triple(off, 0, it.pitch))
            }.sortedWith(
                compareBy({
                    it.first
                }, { it.second > 0 }),
            ).forEach { (tick, velocity, pitch) ->
                val command = if (velocity > 0) ShortMessage.NOTE_ON else ShortMessage.NOTE_OFF
                add(tick, command, pitch, velocity)
            }
        }
        val out = ByteArrayOutputStream()
        MidiSystem.write(sequence, 1, out)
        return out.toByteArray()
    }
}
