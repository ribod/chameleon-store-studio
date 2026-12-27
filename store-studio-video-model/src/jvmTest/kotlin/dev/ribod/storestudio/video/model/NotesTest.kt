package dev.ribod.storestudio.video.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class NotesTest {
    private fun item(vararg notes: String, loop: Double? = null, transpose: Int = 0) =
        NotesItem("a", 1.0, 3.0, notes.toList(), loop, transpose)

    @Test
    fun `notes are read`() {
        assertEquals(Note(0.0, 67, 1.0, 0.8), Note.parse("0 G4 1"))
        assertEquals(Note(1.5, 61, 0.5, 1.0), Note.parse("1.5  C#4 0.5 1"))
        assertEquals(70, Note.parse("0 Bb4 1").pitch)
        assertEquals(69, Note.parse("0 69 1").pitch)
        assertEquals(46, Note.parse("0 open-hat 1", drums = true).pitch)
    }

    @Test
    fun `bad notes are refused`() {
        listOf("", "0 G4", "-1 G4 1", "0 H4 1", "0 G4 0", "0 G4 1 2", "0 128 1", "NaN G4 1")
            .forEach { assertFailsWith<IllegalArgumentException>(it) { Note.parse(it) } }
        assertFailsWith<IllegalArgumentException> { Note.parse("0 G4 1", drums = true) }
        assertFailsWith<IllegalArgumentException> { Note.parse("0 kick 1") }
    }

    @Test
    fun `beats become seconds, transposed and cut at the end`() {
        val played = item("0 C4 1", "3 D4 4", "4 E4 1", transpose = 2).played(120.0)
        assertEquals(
            listOf(PlayedNote(1.0, 1.5, 62, 0.8), PlayedNote(2.5, 3.0, 64, 0.8)),
            played,
        )
    }

    @Test
    fun `a loop repeats until the end`() {
        val played = item("0 kick 1", loop = 1.0, transpose = 5).played(120.0, drums = true)
        assertEquals(listOf(1.0, 1.5, 2.0, 2.5), played.map { it.start })
        assertTrue(played.all { it.pitch == 36 })
        assertEquals(1, item("0 C4 1", loop = 0.0).played(120.0).size)
    }

    @Test
    fun `check says what is wrong with the notes`() {
        val video = VideoProject(
            schemaVersion = VideoProject.SCHEMA_VERSION,
            id = "a",
            size = "100x100",
            duration = 10.0,
            locales = listOf("en-US"),
            tracks = listOf(
                NotesTrack(
                    "music",
                    listOf(item("0 X 1", "3 C4 2"), item(loop = 0.0).copy(id = "b")),
                    pan = 2.0,
                ),
            ),
        )
        val problems = video.check().map { it.error to it.message }
        assertTrue(true to "pan must be between -1 and 1" in problems)
        assertTrue(true to "loop must be more than 0" in problems)
        assertTrue(true to "note \"0 X 1\": \"X\" is not a pitch" in problems)
        assertTrue(false to "note \"3 C4 2\" goes past the end of the item" in problems)
    }
}
