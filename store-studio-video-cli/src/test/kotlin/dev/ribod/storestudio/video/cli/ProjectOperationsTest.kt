package dev.ribod.storestudio.video.cli

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ProjectOperationsTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val videos by lazy { VideoFolder(temporary.newFolder("app", "videos")) }
    private val file by lazy { File(videos.root, "promo.video.json") }

    private fun run(name: String, vararg values: Pair<String, String>): String {
        val operation = OPERATIONS.single { it.name == name }
        val args = Args.of(operation, values.associate { (k, v) -> k to JsonPrimitive(v) })
        return operation.run(videos, args).text
    }

    private fun video(clips: String = "", box: String = "[0.5, 0, 0.5, 1]") = file.writeText(
        """
        { "schemaVersion": 1, "id": "promo", "size": "90x160", "fps": 10, "duration": 2,
          "locales": ["en-US"], $clips
          "tracks": [{ "id": "back", "type": "media", "items": [
            { "id": "a", "start": 0, "end": 2, "color": "#000000" },
            { "id": "b", "start": 1, "end": 2, "color": "#FFFFFF", "box": $box }] }] }
        """.trimIndent(),
    )

    @Test
    fun `verify accepts what was approved and tells when it looks different`() {
        video()
        assertTrue(
            assertThrows(VideoException::class.java) { run("verify") }.message!!.contains("new"),
        )
        run("approve")
        assertTrue(File(temporary.root, "app/.store/videos.json").isFile)
        run("verify")
        video(box = "[0, 0, 0.5, 1]")
        val message = assertThrows(VideoException::class.java) { run("verify") }.message!!
        // Only the second half has the white box
        assertTrue(message, "promo/en-US: it looks different at 1.13, 1.38" in message)
        assertFalse(message, "0.88" in message)
        run("approve", "video" to "promo")
        run("verify", "video" to "promo")
        // Another colour with the same shapes
        file.writeText(file.readText().replace("#000000", "#400000"))
        val colour = assertThrows(VideoException::class.java) { run("verify") }.message!!
        assertTrue(colour, "it looks different at 0.13" in colour)
        file.delete()
        assertTrue(
            assertThrows(VideoException::class.java) { run("verify") }.message!!
                .contains("not there any more"),
        )
    }

    @Test
    fun `sync adds what the project has and the video does not, once`() {
        video(clips = """"clips": { "app": { "src": "clips/app-{device}-{locale}.mov" } },""")
        val asked = arrayOf("locales" to "en-US,es-419", "devices" to "phone,watch,tv")
        assertEquals("promo: added es-419, watch, tv", run("sync", *asked))
        assertEquals(listOf("en-US", "es-419"), videos.open("promo").project.locales)
        assertEquals("1080x1080", videos.open("promo", format = "watch").project.size)
        val before = file.readText()
        assertEquals("promo: it has everything", run("sync", *asked))
        assertEquals(before, file.readText())
        // A video without clips for each device stays in its own shape
        video()
        assertEquals("promo: it has everything", run("sync", "devices" to "tv"))
    }

    @Test
    fun `only a task can be given to Gradle`() {
        val app = temporary.newFolder("project", "app")
        File(app.parentFile, "settings.gradle.kts").writeText("")
        File(app, "build.gradle.kts").writeText("")
        val ran = File(app, "ran")
        File(app.parentFile, "gradlew").apply { writeText("#!/bin/sh\ntouch $ran\n") }
            .setExecutable(true)
        val folder = VideoFolder(File(app, "videos").apply { mkdirs() })
        val operation = OPERATIONS.single { it.name == "clips" }
        listOf("--init-script=/tmp/x.gradle", "test -I x").forEach { task ->
            val args = Args.of(operation, mapOf("task" to JsonPrimitive(task)))
            assertThrows(VideoException::class.java) { operation.run(folder, args) }
        }
        assertFalse(ran.exists())
    }
}
