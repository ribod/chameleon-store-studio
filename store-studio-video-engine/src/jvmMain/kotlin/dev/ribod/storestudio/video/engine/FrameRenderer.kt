package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.ribod.storestudio.video.model.VideoProject
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Surface

/** Draws frames without a window. Use it from one thread at a time. */
public class FrameRenderer(
    project: VideoProject,
    locale: String,
    assets: VideoAssets,
    public val width: Int = project.width,
    /** What nobody paints is transparent and not black. */
    private val transparent: Boolean = false,
    /** Draws with the graphics card when there is one. Two computers may differ in some pixels. */
    fast: Boolean = false,
) : AutoCloseable {
    /** Even, because the usual formats of video cannot be odd. */
    public val height: Int = (width * project.height / project.width / 2 * 2).coerceAtLeast(1)
    public val painter: VideoPainter =
        VideoPainter(project, locale, assets, createFontFamilyResolver())
    private val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.PREMUL)
    private val bitmap = Bitmap().apply { allocPixels(info) }
    private val card = if (fast) MetalCard.context() else null
    private val surface = card?.let { Surface.makeRenderTarget(it, false, info) }
    private val canvas = surface?.canvas ?: Canvas(bitmap)
    private val scope = CanvasDrawScope()

    /** The frame at [seconds] as BGRA pixels, row by row. */
    public fun pixels(seconds: Double): ByteArray {
        draw(seconds)
        return checkNotNull(bitmap.readPixels(info, width * 4))
    }

    public fun png(seconds: Double): ByteArray {
        draw(seconds)
        return Image.makeFromBitmap(bitmap).use { image ->
            checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes
        }
    }

    private fun draw(seconds: Double) {
        if (surface == null) return paint(seconds)
        MetalCard.pool {
            paint(seconds)
            card!!.flushAndSubmit(surface, true)
            check(surface.readPixels(bitmap, 0, 0)) { "The graphics card did not give the picture" }
        }
    }

    private fun paint(seconds: Double) {
        canvas.clear(if (transparent) 0 else 0xFF000000.toInt())
        scope.draw(
            Density(1f),
            LayoutDirection.Ltr,
            canvas.asComposeCanvas(),
            Size(width.toFloat(), height.toFloat()),
        ) { with(painter) { paint(seconds) } }
    }

    override fun close() {
        if (surface == null) canvas.close()
        surface?.close()
        card?.close()
        bitmap.close()
    }

    public companion object {
        /** Whether `fast` can use a graphics card in this computer. */
        public val hasCard: Boolean by lazy {
            MetalCard.context()?.close() != null
        }
    }
}
