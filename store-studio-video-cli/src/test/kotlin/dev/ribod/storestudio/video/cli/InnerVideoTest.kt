package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.model.VideoJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class InnerVideoTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val videos by lazy { VideoFolder(temporary.newFolder("app", "videos")) }

    private fun write(id: String, clip: String, track: String = "media") {
        val json = """{"schemaVersion":1,"id":"$id","size":"90x160","duration":2,
            "locales":["en"],"clips":{"other":{"src":"$clip.video.json"}},"tracks":[
            {"id":"t","type":"$track","items":[{"id":"i","start":0,"end":2,"clip":"other"}]}]}"""
        videos.create(id, VideoJson.parse(json))
    }

    private fun problems(id: String) = videos.check(videos.load(id)).map(VideoFolder::line)

    @Test
    fun `the problems of the videos used as clips are found`() {
        write("outer", "ending")
        assertTrue(problems("outer").single().contains("ending.video.json is missing"))
        write("ending", "nothing")
        assertTrue(problems("outer").single().contains("nothing.video.json is missing"))
    }

    @Test
    fun `a video cannot contain itself`() {
        write("a", "b")
        write("b", "a")
        assertTrue(problems("a").any { "ends up inside itself" in it })
    }

    @Test
    fun `a phone does not accept another video`() {
        write("screen", "screen2", track = "device")
        videos.create(
            "screen2",
            VideoJson.parse(
                """{"schemaVersion":1,"id":"screen2","size":"90x160","duration":2,"locales":["en"]}""",
            ),
        )
        assertEquals(listOf("error: i: a phone cannot show another video yet"), problems("screen"))
    }
}
