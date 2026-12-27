package dev.ribod.storestudio.videos

import android.graphics.Bitmap
import android.graphics.Color
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Writes frames without loss and with transparency. The QuickTime animation codec only stores what
 * changes between frames, so the still parts of a screen take almost nothing.
 */
internal class ClipFile(
    private val out: File,
    ffmpeg: String,
    bitmap: Bitmap,
    fps: Int,
    transparent: Boolean,
) : AutoCloseable {
    private val pixels = ByteBuffer.allocate(bitmap.byteCount)
    private val log = File.createTempFile("chameleon", ".log")
    private val partial = File(out.parentFile, ".${out.name}.part.mov")

    // Both keep every pixel. A screen barely changes between frames; art changes all over
    private val codec =
        if (transparent) {
            listOf("-c:v", "png", "-pred", "mixed")
        } else {
            listOf("-c:v", "qtrle", "-g", "$fps")
        }
    private val process = ProcessBuilder(
        listOf(
            ffmpeg, "-v", "error", "-nostats", "-y",
            "-f", "rawvideo", "-pix_fmt", if (redFirst()) "rgba" else "bgra",
            "-s", "${bitmap.width}x${bitmap.height}", "-r", "$fps", "-i", "-",
        ) + (
            // Android keeps colours multiplied by their alpha and video files do not
            if (transparent) {
                val marked = if (marksAlpha(ffmpeg)) "setparams=alpha_mode=premultiplied," else ""
                listOf("-vf", marked + "unpremultiply=inplace=1", "-pix_fmt", "rgba")
            } else {
                listOf("-pix_fmt", "rgb24")
            }
            ) + codec + partial.path,
    ).redirectErrorStream(true).redirectOutput(log).start()

    fun write(bitmap: Bitmap) {
        pixels.rewind()
        bitmap.copyPixelsToBuffer(pixels)
        process.outputStream.write(pixels.array())
    }

    /** Only a finished clip takes the final name. */
    fun finish() {
        process.outputStream.close()
        check(process.waitFor() == 0) { "ffmpeg could not write $out: ${log.readText()}" }
        Files.move(partial.toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    override fun close() {
        process.destroyForcibly()
        partial.delete()
        log.delete()
    }

    /** Since ffmpeg 8 the filters have to be told; the ones before do not know the option. */
    private fun marksAlpha(ffmpeg: String): Boolean {
        val process = ProcessBuilder(ffmpeg, "-hide_banner", "-h", "filter=setparams")
            .redirectErrorStream(true).start()
        return "alpha_mode" in process.inputStream.bufferedReader().readText()
    }

    /** The native code of each system keeps red and blue in its own order. */
    private fun redFirst(): Boolean {
        val dot = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        dot.eraseColor(Color.RED)
        val bytes = ByteBuffer.allocate(4)
        dot.copyPixelsToBuffer(bytes)
        return bytes[0] == 0xFF.toByte()
    }
}
