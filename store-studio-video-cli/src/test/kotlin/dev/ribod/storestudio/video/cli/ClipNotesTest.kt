package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.model.Timeline
import dev.ribod.storestudio.video.model.VideoJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ClipNotesTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val videos by lazy { VideoFolder(temporary.newFolder("app", "videos")) }

    private fun clip(locale: String, open: Double) {
        val clips = File(videos.root, "clips").apply { mkdirs() }
        File(clips, "app-$locale.mov").writeText("")
        File(clips, "app-$locale.clip.json").writeText(
            """{"marks":{"open":$open,"unused":1},
            "zones":{"pay":[[0,0,0,1,0.1]],"card":[[0,0,0,1,0.1]],"unused":[[0,0,0,1,0.1]]}}""",
        )
    }

    @Test
    fun `a clip brings its marks and zones and the video can replace them`() {
        clip("en", 2.0)
        clip("es", 3.0)
        val text = """{"schemaVersion":1,"id":"v","size":"90x160","duration":2,"locales":["en","es"],
            "clips":{"app":{"src":{"en":"clips/app-en.mov","es":"clips/app-es.mov"},
            "zones":{"card":[0,0.5,1,0.1]}}},"tracks":[
            {"id":"p","type":"device","items":[{"id":"i","start":0,"end":2,"clip":"app","from":"open"}]},
            {"id":"l","type":"lift","items":[{"id":"a","start":0,"end":1,"zone":"pay"},
            {"id":"b","start":1,"end":2,"zone":"card"}]}]}"""
        videos.create("v", VideoJson.parse(text))
        val video = videos.load("v")
        assertEquals(emptyList<Any>(), videos.check(video))
        val clip = video.clips.getValue("app")
        assertEquals(3.0, Timeline(video, "es").resolve(clip.marks.getValue("open")), 0.0)
        assertEquals(0.5, clip.zones.getValue("card").resolve("es").at(0.0).y, 0.0)
        assertEquals(setOf("card", "pay"), clip.zones.keys)
        // They are read every time and never copied to the file of the video
        assertFalse("pay\":" in videos.text("v"))
        // The preview page gets every mark and zone so Pick sees unused parts of the app
        val all = videos.openText(videos.text("v"), format = null, onlyUsed = false).project
            .clips.getValue("app")
        assertEquals(setOf("open", "unused"), all.marks.keys)
        assertEquals(setOf("card", "pay", "unused"), all.zones.keys)
        assertFalse("unused" in videos.text("v"))
    }

    @Test
    fun `a zone the clip no longer has is an error`() {
        clip("en", 2.0)
        val text = """{"schemaVersion":1,"id":"v","size":"90x160","duration":2,"locales":["en"],
            "clips":{"app":{"src":"clips/app-en.mov"}},"tracks":[
            {"id":"p","type":"device","items":[{"id":"i","start":0,"end":2,"clip":"app"}]},
            {"id":"l","type":"tap","items":[{"id":"a","start":0,"end":1,"zone":"gone"}]}]}"""
        videos.create("v", VideoJson.parse(text))
        assertTrue(videos.check(videos.load("v")).single().message.contains("no zone \"gone\""))
    }
}
