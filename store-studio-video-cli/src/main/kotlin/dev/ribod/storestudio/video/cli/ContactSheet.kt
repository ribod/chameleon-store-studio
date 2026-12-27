package dev.ribod.storestudio.video.cli

import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Surface

/** Puts pictures of the same size in rows. */
internal fun contactSheet(pictures: List<ByteArray>, columns: Int): ByteArray {
    val images = pictures.map(Image::makeFromEncoded)
    val gap = 6
    val (w, h) = images[0].width to images[0].height
    val rows = (images.size + columns - 1) / columns
    return Surface.makeRasterN32Premul(
        columns * (w + gap) - gap,
        rows * (h + gap) - gap,
    ).use { surface ->
        images.forEachIndexed { i, image ->
            surface.canvas.drawImage(
                image,
                (i % columns * (w + gap)).toFloat(),
                (i / columns * (h + gap)).toFloat(),
            )
            image.close()
        }
        surface.makeImageSnapshot().use {
            checkNotNull(it.encodeToData(EncodedImageFormat.PNG)).bytes
        }
    }
}
