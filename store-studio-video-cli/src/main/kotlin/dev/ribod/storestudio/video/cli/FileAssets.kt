package dev.ribod.storestudio.video.cli

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import dev.ribod.storestudio.video.engine.VideoAssets
import dev.ribod.storestudio.video.model.VideoProject
import org.jetbrains.skia.Image

/** Assets read from the folder of the video. */
class FileAssets(private val folder: VideoFolder, private val project: VideoProject) :
    VideoAssets,
    AutoCloseable {
    private val fps = project.fps
    private val images = HashMap<String, ImageBitmap?>()
    private val fonts = HashMap<Pair<String, Int>, FontFamily?>()
    private val videos = HashMap<String, VideoProject?>()
    private val readers = ArrayList<Pair<String, ClipReader>>()

    /** Nanoseconds spent waiting for the frames of the clips. */
    var reading: Long = 0
        private set

    override fun image(path: String): ImageBitmap? = images.getOrPut(path) {
        folder.asset(path).takeIf { it.isFile }
            ?.let { file ->
                Image.makeFromEncoded(file.readBytes()).use { it.toComposeImageBitmap() }
            }
    }

    override fun video(path: String): VideoProject? = videos.getOrPut(path) {
        if (VideoFolder.isVideo(path) &&
            folder.asset(path).isFile
        ) {
            folder.openFile(path, project.locales, project.format).project
        } else {
            null
        }
    }

    override fun font(path: String, weight: Int): FontFamily? = fonts.getOrPut(path to weight) {
        val file = folder.asset(path).takeIf { it.isFile } ?: return@getOrPut null
        val axes = FontVariation.Settings(FontVariation.weight(weight.coerceIn(1, 1000)))
        FontFamily(
            Font("$path-$weight", file.readBytes(), FontWeight(weight), variationSettings = axes),
        )
    }

    /**
     * The same recording can be on screen at two different times, so each place gets a reader and
     * none has to jump back on every frame.
     */
    override fun clip(path: String, second: Double): ImageBitmap? {
        val started = System.nanoTime()
        return read(path, second).also { reading += System.nanoTime() - started }
    }

    private fun read(path: String, second: Double): ImageBitmap? {
        val step = (second * fps + 1e-6).toInt()
        val index = readers.indexOfFirst { (file, reader) ->
            file == path && step - reader.position in 0..ClipReader.NEAR
        }
        val entry = if (index >= 0) {
            readers.removeAt(index)
        } else {
            val file = folder.asset(path)
            if (!file.isFile) return null
            if (readers.size >= MAX_READERS) readers.removeAt(0).second.close()
            path to ClipReader(file, fps)
        }
        readers += entry
        return entry.second.frame(second)
    }

    override fun close() = closeClips()

    /** The pictures and fonts stay for the next part of the video. */
    fun closeClips() {
        readers.forEach { it.second.close() }
        readers.clear()
    }

    private companion object {
        /**
         * Clips on screen at once before one has to be opened again for every frame, which is very
         * slow. Each open one holds a picture and a small ffmpeg.
         */
        const val MAX_READERS = 12
    }
}
