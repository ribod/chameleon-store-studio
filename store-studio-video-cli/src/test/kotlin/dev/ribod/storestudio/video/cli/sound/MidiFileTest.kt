package dev.ribod.storestudio.video.cli.sound

import dev.ribod.storestudio.video.cli.Args
import dev.ribod.storestudio.video.cli.OPERATIONS
import dev.ribod.storestudio.video.cli.VideoException
import dev.ribod.storestudio.video.cli.VideoFolder
import dev.ribod.storestudio.video.model.Instrument
import dev.ribod.storestudio.video.model.Note
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MidiFileTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val song = MidiSong(
        tempo = 100.0,
        parts = listOf(
            MidiPart(0, Instrument.BASS, listOf(Note(0.0, 40, 1.0), Note(1.0, 40, 0.5, 1.0))),
            MidiPart(9, Instrument.DRUMS, listOf(Note(0.0, 36, 0.25), Note(0.5, 46, 0.25))),
        ),
    )

    private fun fourNotes() = javaClass.getResource("/four-notes.mid")!!.readBytes()

    private fun rounded(notes: List<Note>) =
        notes.map { it.copy(velocity = Math.round(it.velocity * 100) / 100.0) }

    @Test
    fun `a song comes back as it was written`() {
        val back = MidiFile.read(MidiFile.write(song))
        assertEquals(100.0, back.tempo, 0.0)
        assertEquals(song.parts, back.parts.map { it.copy(notes = rounded(it.notes)) })
    }

    @Test
    fun `the notes of a file from another program come out`() {
        // C4 E4 G4 C5 at 120 BPM and 480 ticks per beat, velocity 100
        val read = MidiFile.read(fourNotes())
        assertEquals(120.0, read.tempo, 0.0)
        val velocity = 100 / 127.0
        assertEquals(
            listOf(
                Note(0.0, 60, 0.5, velocity),
                Note(0.5, 64, 0.5, velocity),
                Note(1.0, 67, 1.0, velocity),
                Note(2.0, 72, 4.0, velocity),
            ),
            read.parts.single().notes,
        )
    }

    @Test
    fun `something else is refused`() {
        assertThrows(VideoException::class.java) { MidiFile.read("hello".toByteArray()) }
    }

    @Test
    fun `a file is imported into a video and exported again`() {
        val videos = VideoFolder(temporary.newFolder("app", "videos"))
        fun cli(vararg words: String): String {
            val operation = OPERATIONS.single { it.name == words[0] }
            return operation.run(videos, Args.parse(operation, words.drop(1))).text
        }
        val source = temporary.newFile("song.mid").apply { writeBytes(MidiFile.write(song)) }
        cli("create", "demo", "--duration", "10")
        cli("import-midi", "demo", "--file", source.path, "--start", "1")
        val shown = cli("show", "demo")
        assertTrue(shown, "\"1 E2 0.5 1\"" in shown && "\"0.5 open-hat 0.25 0.8\"" in shown)
        assertEquals("Everything is fine", cli("check", "demo"))
        val back = MidiFile.read(File(cli("export-midi", "demo")).readBytes())
        // One second of silence at 100 BPM is 1.6667 beats
        assertEquals(listOf(Instrument.BASS, Instrument.DRUMS), back.parts.map { it.instrument })
        assertEquals(100.0 / 60, back.parts[0].notes[0].beat, 0.002)
        assertThrows(VideoException::class.java) { cli("export-midi", "demo", "--track", "no") }
    }
}
