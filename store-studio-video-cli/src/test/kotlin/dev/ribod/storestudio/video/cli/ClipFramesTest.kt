package dev.ribod.storestudio.video.cli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ClipFramesTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private fun makeClip(target: File, color: String, duration: Double = 0.5) {
        target.parentFile.mkdirs()
        Ffmpeg.run(
            listOf(
                Ffmpeg.ffmpeg, "-v", "error", "-y", "-f", "lavfi",
                "-i", "color=$color:s=64x64:r=30:d=$duration",
                "-c:v", "qtrle", target.path,
            ),
        )
    }

    @Test
    fun `probes once per version, cleans running processes, and deletes old folders`() {
        val videos = VideoFolder(temporary.newFolder("app", "videos"))
        val clip = File(videos.root, "clips/app.mov")
        makeClip(clip, "red")

        var probes = 0
        ClipFrames(videos) {
            probes++
            false
        }.use { frames ->
            val first0 = frames.picture("clips/app.mov", 0)
            val first1 = frames.picture("clips/app.mov", 1)
            val first2 = frames.picture("clips/app.mov", 2)
            assertNotNull(first0)
            assertNotNull(first1)
            assertNotNull(first2)
            assertEquals(1, probes)

            val previewRoot = File(videos.build, "preview")
            val firstFolder = first0!!.parentFile
            assertEquals(listOf(firstFolder), previewRoot.listFiles().orEmpty().toList())

            // Wait briefly for ffmpeg to exit and onExit() to remove it from running
            val limit = System.nanoTime() + 5_000_000_000L
            while (frames.running.isNotEmpty() && System.nanoTime() < limit) {
                Thread.sleep(20)
            }
            assertTrue("running should be empty after exit", frames.running.isEmpty())

            // Re-record the same clip with different content and timestamp
            makeClip(clip, "blue", duration = 0.6)
            clip.setLastModified(clip.lastModified() + 5_000)

            val second0 = frames.picture("clips/app.mov", 0)
            assertNotNull(second0)
            val secondFolder = second0!!.parentFile
            assertNotEquals(firstFolder, secondFolder)
            assertEquals(2, probes)
            assertEquals(listOf(secondFolder), previewRoot.listFiles().orEmpty().toList())
        }
    }

    @Test
    fun `says where the picture changes and makes another size only when it is asked for`() {
        val videos = VideoFolder(temporary.newFolder("app", "videos"))
        val clip = File(videos.root, "clips/app.mov").apply { parentFile.mkdirs() }
        // Half a second still, then another picture
        Ffmpeg.run(
            listOf(
                Ffmpeg.ffmpeg, "-v", "error", "-y",
                "-f", "lavfi", "-i", "color=red:s=800x400:r=30:d=0.5",
                "-f", "lavfi", "-i", "color=blue:s=800x400:r=30:d=0.5",
                "-filter_complex", "[0][1]concat", "-c:v", "qtrle", clip.path,
            ),
        )
        ClipFrames(videos).use { frames ->
            assertEquals("0,15", frames.changes("clips/app.mov", 360))
            val small = frames.picture("clips/app.mov", 0, 360)!!
            val large = frames.picture("clips/app.mov", 0, 720)!!
            assertEquals(listOf(360, 720), listOf(small, large).map { Ffmpeg.probe(it).width })
            assertTrue("the other size stays", small.isFile)
            assertEquals(null, frames.changes("clips/none.mov", 360))
        }
    }
}
