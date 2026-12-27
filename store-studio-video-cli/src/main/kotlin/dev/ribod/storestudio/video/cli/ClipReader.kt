package dev.ribod.storestudio.video.cli

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import java.io.File
import java.io.InputStream

/**
 * Reads one video file forwards. Phones record frames only when something changes, so ffmpeg fills
 * the gaps: each step holds the last frame at or before its time.
 */
class ClipReader(private val file: File, private val fps: Int) : AutoCloseable {
    private val info = Ffmpeg.probe(file).also {
        if (!it.hasVideo) throw VideoException("$file has no video")
    }

    // More detail than any device on the canvas needs only makes it slower
    private val scale = minOf(1.0, MAX_SIDE.toDouble() / minOf(info.width, info.height))
    private val width = (info.width * scale).toInt() / 2 * 2
    private val height = (info.height.toLong() * width / info.width).toInt() / 2 * 2
    private val alpha = if (info.hasAlpha) ColorAlphaType.PREMUL else ColorAlphaType.OPAQUE
    private val image = ImageInfo(width, height, ColorType.BGRA_8888, alpha)
    private var process: Process? = null
    private var stream: InputStream? = null
    private var shown: Bitmap? = null

    /** The step that [frame] returned last, or -1. */
    var position: Int = -1
        private set

    fun frame(second: Double): ImageBitmap? {
        val last = ((info.duration * fps).toInt() - 1).coerceAtLeast(0)
        val wanted = (second * fps + 1e-6).toInt().coerceIn(0, last)
        if (wanted < position || wanted - position > NEAR || process == null) open(wanted)
        var next: ByteArray? = null
        while (position < wanted) {
            // After the end of the file the last frame stays
            next = readFrame() ?: next.also { position = wanted - 1 }
            position++
        }
        next?.let {
            shown?.close()
            shown = Bitmap().apply {
                // The overload that also takes the row size loses it, and then nothing is drawn
                allocPixels(image)
                check(installPixels(it))
                setImmutable()
            }
        }
        return shown?.asComposeImageBitmap()
    }

    private fun readFrame(): ByteArray? = stream!!.readNBytes(image.computeMinByteSize()).takeIf {
        it.size ==
            image.computeMinByteSize()
    }

    private fun open(step: Int) {
        stop()
        val start = step.toDouble() / fps
        process = ProcessBuilder(
            Ffmpeg.ffmpeg, "-v", "error", "-nostdin",
            // Starts at the key frame before the time and keeps the original times, so the last
            // frame before a long still part is not lost
            "-noaccurate_seek", "-ss", "$start", "-copyts", "-start_at_zero", "-i", file.path,
            "-an", "-vf",
            "fps=$fps:round=up:start_time=$start,scale=$width:$height,format=bgra" +
                if (info.hasAlpha) ",premultiply=inplace=1,format=bgra" else "",
            "-fps_mode", "passthrough", "-f", "rawvideo", "-",
        ).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        stream = process!!.inputStream.buffered(1 shl 20)
        position = step - 1
    }

    private fun stop() {
        process?.destroyForcibly()
        stream?.close()
        process = null
    }

    override fun close() {
        stop()
        shown?.close()
        shown = null
    }

    companion object {
        /** Steps worth reading through instead of opening the file again. */
        const val NEAR = 90

        /** Pixels of the short side. */
        const val MAX_SIDE = 1440
    }
}
