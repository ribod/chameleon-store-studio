package dev.ribod.storestudio.video.model

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class VideoJsonTest {
    private val text = javaClass.getResource("/version-1.video.json")!!.readText()

    @Test
    fun `a version 1 file is read and written back unchanged`() {
        assertEquals(text, VideoJson.format(VideoJson.parse(text)))
        val video = VideoJson.decode(text)
        assertEquals(1080 to 1920, video.width to video.height)
        assertEquals(480, video.frameCount)
        assertEquals(6, video.tracks.size)
        assertEquals(emptyList(), video.check())
    }

    @Test
    fun `a wrong field names the element`() {
        val broken = text.replace("\"start\": 2.4", "\"start\": \"soon\"")
        val message = assertFailsWith<VideoFormatException> { VideoJson.decode(broken) }.message!!
        assertContains(message, "notice-up")
        assertContains(message, "start")
    }

    @Test
    fun `an unknown field is an error and not silently lost`() {
        val typo = text.replace("\"fadeOut\"", "\"fadeout\"")
        val message = assertFailsWith<VideoFormatException> { VideoJson.decode(typo) }.message!!
        assertContains(message, "fadeout")
    }

    @Test
    fun `a newer format asks to update`() {
        val newer = text.replace("\"schemaVersion\": 1", "\"schemaVersion\": 2")
        assertContains(
            assertFailsWith<VideoFormatException> { VideoJson.decode(newer) }.message!!,
            "newer Chameleon",
        )
        assertFailsWith<VideoFormatException> { VideoJson.decode("[]") }
        assertFailsWith<VideoFormatException> { VideoJson.decode("{") }
    }

    @Test
    fun `check finds every kind of mistake`() {
        fun check(from: String, to: String): List<Problem> {
            assertContains(text, from)
            return VideoJson.decode(text.replace(from, to)).check()
        }
        fun error(from: String, to: String, where: String) =
            assertContains(check(from, to).filter { it.error }.map { it.where }, where)
        error("\"id\": \"t2\"", "\"id\": \"t1\"", "t1")
        error("\"clip\": \"app\", \"from\": \"notice\"", "\"clip\": \"nope\"", "home")
        error("\"from\": \"inbox\"", "\"from\": \"nope\"", "inbox")
        error("\"focus\": \"notice\"", "\"focus\": \"nope\"", "c2")
        error("\"start\": 7, \"end\": 8", "\"start\": 7, \"end\": 9", "ending")
        error("\"start\": 7, \"end\": 8", "\"start\": 7, \"end\": 6", "ending")
        error("#3F7BFF", "blue", "blue")
        error("  \"font\": \"assets/inter.ttf\",\n", "", "t1")
        error("1080x1920", "1080", "sample")

        val warnings = check(", \"en-US\": \"Going to the\\nconference?\"", "")
        assertEquals(listOf(false to "t1"), warnings.map { it.error to it.where })
    }

    @Test
    fun `every colour of a text is checked`() {
        fun wrong(field: String) = VideoJson.decode(
            """{"schemaVersion":1,"id":"v","size":"90x160","duration":2,"locales":["en"],"font":"f",
            "tracks":[{"id":"t","type":"text","items":[
            {"id":"one","start":0,"end":2,"text":"Hi",$field}]}]}""",
        ).check().filter { it.error }.map { it.where }
        assertEquals(listOf("one"), wrong(""""colors":["#FFFFFF","blue"]"""))
        assertEquals(listOf("one"), wrong(""""highlight":"yellow""""))
    }
}
