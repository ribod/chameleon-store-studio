package dev.ribod.storestudio.video.cli

import androidx.compose.ui.graphics.toPixelMap
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ClipReaderTest {
    @get:Rule
    val temporary = TemporaryFolder()

    @Test
    fun `a transparent clip keeps its shape, colour and transparency`() {
        val file = File(temporary.root, "art.mov")
        Ffmpeg.run(
            listOf(
                Ffmpeg.ffmpeg, "-v", "error", "-f", "lavfi", "-i",
                "color=0x00FF00@0.5:s=64x32:d=1:r=10,format=rgba," +
                    "geq=r=0:g=255:b=0:a='if(lt(X,32),128,0)'",
                "-c:v", "qtrle", "-pix_fmt", "argb", file.path,
            ),
        )
        ClipReader(file, 10).use { reader ->
            val pixels = reader.frame(0.5)!!.toPixelMap()
            assertEquals(1f, pixels[16, 16].green, 0.02f)
            assertEquals(0f, pixels[16, 16].red, 0.02f)
            assertEquals(0.5f, pixels[16, 16].alpha, 0.02f)
            assertEquals(0f, pixels[48, 16].alpha, 0f)
        }
    }
}
