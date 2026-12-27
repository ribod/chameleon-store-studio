package dev.ribod.storestudio.video.cli.sound

import dev.ribod.storestudio.video.model.Instrument
import dev.ribod.storestudio.video.model.NotesItem
import dev.ribod.storestudio.video.model.NotesTrack
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class NotesSoundTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private fun track(
        vararg notes: String,
        instrument: Instrument = Instrument.PIANO,
        reverb: Double = 0.0,
        volume: Double = 1.0,
        end: Double = 2.0,
    ) = NotesTrack(
        id = "t",
        items = listOf(NotesItem("a", 0.0, end, notes.toList())),
        instrument = instrument,
        reverb = reverb,
        volume = volume,
    )

    /** Left and right of a WAV made by the synth, from -1 to 1. */
    private fun read(file: File): Pair<FloatArray, FloatArray> {
        val bytes = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(48_000, bytes.getInt(24))
        val count = bytes.getInt(40) / 4
        fun side(i: Int) = FloatArray(count) { bytes.getShort(44 + it * 4 + i * 2) / 32767f }
        return side(0) to side(1)
    }

    private fun play(track: NotesTrack) = read(NotesSound.file(track, temporary.newFolder()))

    @Test
    fun `it lasts until the end of the last item, plus the tail of the reverb`() {
        assertEquals(96_000, play(track("0 C4 1")).first.size)
        val wet = play(track("3.5 C4 0.5", reverb = 1.0)).first.size
        assertTrue("$wet", wet > 96_000 && wet <= 192_000)
    }

    @Test
    fun `it never goes over the ceiling`() {
        val chord = (40..88 step 3).map { "0 $it 2 1" }.toTypedArray()
        val (left, right) = play(track(*chord, volume = 2.0, reverb = 1.0))
        val peak = (left + right).maxOf { abs(it) }
        assertTrue("$peak", peak in 0.5f..0.944f)
    }

    @Test
    fun `the same track gives the same bytes and is made once`() {
        val folder = temporary.newFolder()
        val track = track("0 C4 1", "1 E4 1", instrument = Instrument.MANDOLIN, reverb = 0.3)
        val first = NotesSound.file(track, folder)
        val other = NotesSound.file(track, temporary.newFolder())
        assertArrayEquals(first.readBytes(), other.readBytes())
        first.writeText("kept")
        assertEquals("kept", NotesSound.file(track, folder).readText())
    }

    @Test
    fun `every instrument and drum sounds`() {
        for (instrument in Instrument.entries) {
            val notes = if (instrument == Instrument.DRUMS) {
                listOf("kick", "snare", "clap", "hat", "open-hat", "shaker", "tom", "crash")
            } else {
                listOf("C2", "C4", "C6")
            }
            for (note in notes) {
                val (left, _) = play(track("0 $note 1", instrument = instrument))
                val energy = left.sumOf { (it * it).toDouble() }
                assertTrue("$instrument $note: $energy", energy > 1)
            }
        }
    }

    @Test
    fun `a piano A4 is 440 Hz`() {
        val (left, _) = play(track("0 A4 2"))
        // One second of samples, so that each step of the transform is 1 Hz
        val strongest = (100..2000).maxBy { hz ->
            var x = 0.0
            var y = 0.0
            for (i in 0 until 48_000) {
                x += left[i] * cos(2 * PI * hz * i / 48_000)
                y += left[i] * sin(2 * PI * hz * i / 48_000)
            }
            hypot(x, y)
        }
        assertEquals(440.0, strongest.toDouble(), 1.0)
    }

    @Test
    fun `thirty seconds with 400 notes take less than 3 s`() {
        for (instrument in Instrument.entries) {
            val notes = Array(400) {
                val pitch = if (instrument == Instrument.DRUMS) "crash" else "${48 + it % 24}"
                "${it * 0.15} $pitch 0.5"
            }
            val track = track(*notes, instrument = instrument, reverb = 0.3, end = 30.0)
            val folder = temporary.newFolder()
            val before = System.nanoTime()
            NotesSound.file(track, folder)
            val seconds = (System.nanoTime() - before) / 1e9
            println("$instrument: $seconds s")
            assertTrue("$instrument: $seconds s", seconds < 3)
        }
    }
}
