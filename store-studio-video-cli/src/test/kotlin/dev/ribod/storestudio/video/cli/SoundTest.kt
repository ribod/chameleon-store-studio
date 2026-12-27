package dev.ribod.storestudio.video.cli

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

class SoundTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val videos by lazy { VideoFolder(temporary.newFolder("app", "videos")) }

    private fun run(name: String, vararg values: Pair<String, String>): String {
        val operation = OPERATIONS.single { it.name == name }
        val args = Args.of(operation, values.associate { (k, v) -> k to JsonPrimitive(v) })
        return operation.run(videos, args).text
    }

    /** A song of 6 s, and a subtitle at the second 2. */
    private fun video() {
        val assets = File(videos.root, "assets").apply { mkdirs() }
        fun tone(name: String, pitch: Int, seconds: Int) = Ffmpeg.run(
            listOf(
                Ffmpeg.ffmpeg,
                "-v",
                "error",
                "-f",
                "lavfi",
                "-i",
                "sine=$pitch:d=$seconds",
                File(assets, name).path,
            ),
        )
        tone("song.wav", 440, 6)
        File(videos.root, "talk.video.json").writeText(
            """
            { "schemaVersion": 1, "id": "talk", "size": "64x64", "fps": 10, "duration": 6,
              "locales": ["en-US", "es-419"],
              "tracks": [
                { "id": "music", "type": "audio", "items": [
                  { "id": "song", "start": 0, "end": 6, "src": "assets/song.wav" }] },
                { "id": "subs", "type": "subtitles", "burn": false, "items": [
                  { "id": "hi", "start": 2, "end": 3,
                    "text": { "en-US": "Hello", "es-419": "Hola" } }] }] }
            """.trimIndent(),
        )
    }

    /** How loud the song is around a second. */
    private fun song(file: File, second: Double): Double {
        val raw = File(temporary.root, "part.raw")
        Ffmpeg.run(
            listOf(
                Ffmpeg.ffmpeg, "-v", "error", "-y", "-ss", "$second", "-t", "0.2", "-i", file.path,
                "-af", "lowpass=600,lowpass=600,lowpass=600", "-ac", "1", "-f", "s16le", raw.path,
            ),
        )
        val samples = ByteBuffer.wrap(raw.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer().let { b -> List(b.limit()) { b[it] / 32768.0 } }
        return sqrt(samples.sumOf { it * it } / samples.size)
    }

    @Test
    fun `several workers write the same frames and the same length as one`() {
        video()
        val project = videos.load("talk")
        val one = Exporter(videos, project, 1).export("en-US", File(temporary.root, "1.mp4"))
        val three = Exporter(videos, project, 3).export("en-US", File(temporary.root, "3.mp4"))
        fun frames(file: File) = Ffmpeg.run(
            listOf(
                Ffmpeg.ffmpeg, "-v", "error", "-i", file.path, "-map", "0:v",
                "-f", "framecrc", "-",
            ),
        ).lines().count { it.startsWith("0,") }
        assertEquals(60, frames(one))
        assertEquals(60, frames(three))
        assertTrue(abs(Ffmpeg.probe(three).duration - 6.0) < 0.05)
        assertEquals(emptyList<String>(), temporary.root.list()!!.filter { "piece" in it })
    }

    @Test
    fun `subtitles go out and come in line by line for each language`() {
        video()
        run("export-subtitles", "video" to "talk", "out" to temporary.root.path)
        assertEquals(
            "1\n00:00:02,000 --> 00:00:03,000\nHola\n",
            File(temporary.root, "talk-es-419.srt").readText(),
        )
        fun file(vararg lines: String) = File(temporary.root, "in.vtt").apply {
            val times = listOf("00:01.000 --> 00:02.500 align:start", "00:03.000 --> 00:04.000")
            val cues = lines.zip(times) { text, time -> "$time\n$text" }
            writeText("\uFEFFWEBVTT\r\n\r\n" + cues.joinToString("\n\n"))
        }.path
        run("import-subtitles", "video" to "talk", "file" to file("<i>One</i>", "Two"))
        run(
            "import-subtitles",
            "video" to "talk",
            "file" to file("Uno", "Dos"),
            "locale" to "es-419",
        )
        fun lines(locale: String) = SubtitleFile.lines(videos.load("talk"), locale)!!
            .map { Triple(it.start, it.end, it.text) }
        assertEquals(
            listOf(Triple(1.0, 2.5, "One"), Triple(2.0, 3.0, "Hello"), Triple(3.0, 4.0, "Two")),
            lines("en-US"),
        )
        assertEquals(listOf("Uno", "Hola", "Dos"), lines("es-419").map { it.third })
    }

    @Test
    fun `written notes sound in the export at their second`() {
        video()
        run("remove", "video" to "talk", "id" to "music")
        val notes = """{"tempo": 60, "instrument": "piano"}"""
        val values = Json.parseToJsonElement(notes)
        val add = OPERATIONS.single { it.name == "add-track" }
        val track = mapOf("video" to "talk", "id" to "tune", "type" to "notes")
            .mapValues { JsonPrimitive(it.value) }
        add.run(videos, Args.of(add, track + ("values" to values)))
        val item = """{"id": "a", "start": 0, "end": 6, "notes": ["4 A3 1 0.9"]}"""
        val put = OPERATIONS.single { it.name == "add" }
        val where = mapOf("video" to "talk", "track" to "tune").mapValues {
            JsonPrimitive(it.value)
        }
        put.run(videos, Args.of(put, where + ("item" to Json.parseToJsonElement(item))))
        val out = Exporter(
            videos,
            videos.load("talk"),
        ).export("en-US", File(temporary.root, "n.mp4"))
        assertTrue(song(out, 1.0) < 0.001)
        assertTrue(song(out, 4.1) > 0.02)
    }
}
