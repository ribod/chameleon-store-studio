package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.ribod.storestudio.video.model.Pose
import dev.ribod.storestudio.video.model.parseColor
import dev.ribod.storestudio.video.model.smoothstep
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal fun color(text: String): Color = Color((parseColor(text) ?: 0xFFFF00FF).toInt())

internal fun roundRect(rect: Rect, radius: Float): Path =
    Path().apply { addRoundRect(RoundRect(rect, CornerRadius(radius))) }

/** Distance from the viewer to the canvas, in canvas widths. */
internal const val VIEWER = 2.5

/**
 * Draws on the plane of the phone. Inside [block] the origin is the focused place of the screen,
 * one unit is one canvas pixel and [z] pixels separate the plane from the phone.
 */
internal fun DrawScope.onPhone(pose: Pose, z: Double, block: DrawScope.() -> Unit) {
    val distance = VIEWER * size.width
    val r = PI / 180
    val (cr, sr) = cos(pose.roll * r) to sin(pose.roll * r)
    val (cy, sy) = cos(pose.yaw * r) to sin(pose.yaw * r)
    val (cp, sp) = cos(pose.pitch * r) to sin(pose.pitch * r)
    // Same turns as Pose.project (roll, yaw, pitch), as one perspective matrix
    val x = doubleArrayOf(cr * cy, -sr * cy, z * sy)
    val depth = doubleArrayOf(-cr * sy, sr * sy, z * cy)
    val turned = doubleArrayOf(sr, cr, 0.0)
    val y = DoubleArray(3) { turned[it] * cp - depth[it] * sp }
    val near = DoubleArray(3) { turned[it] * sp + depth[it] * cp }
    val w = doubleArrayOf(-near[0] / distance, -near[1] / distance, 1 - near[2] / distance)
    val centerX = pose.x * size.width
    val centerY = pose.y * size.height
    val matrix = Matrix()
    for ((column, index) in listOf(0 to 0, 1 to 1, 3 to 2)) {
        matrix[column, 0] = (x[index] + centerX * w[index]).toFloat()
        matrix[column, 1] = (y[index] + centerY * w[index]).toFloat()
        matrix[column, 3] = w[index].toFloat()
    }
    withTransform({ transform(matrix) }, block)
}

/** Draws the [source] part (fractions) of an image into [target]. */
internal fun DrawScope.image(
    image: ImageBitmap,
    target: Rect,
    source: Rect = Rect(0f, 0f, 1f, 1f),
    alpha: Float = 1f,
) {
    val left = (source.left * image.width).roundToInt().coerceIn(0, image.width - 1)
    val top = (source.top * image.height).roundToInt().coerceIn(0, image.height - 1)
    val width = (source.width * image.width).roundToInt().coerceIn(1, image.width - left)
    val height = (source.height * image.height).roundToInt().coerceIn(1, image.height - top)
    // Whole units would make a moving picture shake, so the exact place goes in the transform
    withTransform({
        translate(target.left, target.top)
        scale(target.width / width, target.height / height, Offset.Zero)
    }) {
        drawImage(
            image = image,
            srcOffset = IntOffset(left, top),
            srcSize = IntSize(width, height),
            dstSize = IntSize(width, height),
            alpha = alpha,
            filterQuality = FilterQuality.Medium,
        )
    }
}

/** Fills [target] without deforming the image; what does not fit is left out. */
internal fun DrawScope.cover(image: ImageBitmap, target: Rect, zoom: Float, alpha: Float) {
    val scale = maxOf(target.width / image.width, target.height / image.height) * zoom
    val w = target.width / scale / image.width
    val h = target.height / scale / image.height
    image(image, target, Rect(Offset((1 - w) / 2, (1 - h) / 2), Size(w, h)), alpha)
}

/**
 * Soft shadows drawn once, small, and stretched every time they are used. A real blur is computed
 * again on the CPU for every frame in which the phone moves, which is too slow in the browser.
 */
internal class Shadows {
    private val drawn = HashMap<List<Int>, ImageBitmap>()

    /** The shadow of [rect]. [blur] is how far it reaches; it sits [dy] below. */
    fun DrawScope.shadow(rect: Rect, radius: Float, blur: Float, dy: Float, alpha: Float) {
        val outside = rect.inflate(blur)
        val scale = DETAIL / maxOf(outside.width, outside.height)
        val w = (outside.width * scale).roundToInt().coerceAtLeast(1)
        val h = (outside.height * scale).roundToInt().coerceAtLeast(1)
        val key = listOf(w, h, (blur * scale).roundToInt(), (radius * scale).roundToInt())
        val picture = drawn.getOrPut(key) {
            make(w, h, radius * scale, blur * scale)
        }
        image(picture, outside.translate(0f, dy), alpha = alpha.coerceIn(0f, 1f))
    }

    private fun make(w: Int, h: Int, radius: Float, blur: Float): ImageBitmap {
        val picture = ImageBitmap(w, h)
        val canvas = Canvas(picture)
        val steps = 48
        var covered = 0f
        for (step in 0 until steps) {
            // From the largest to the smallest shape, each one a little darker
            val inset = 2 * blur * step / steps
            val wanted = smoothstep((step + 1.0) / steps).toFloat()
            val paint = Paint().apply {
                color =
                    Color.Black.copy(alpha = ((wanted - covered) / (1 - covered)).coerceIn(0f, 1f))
            }
            covered = wanted
            val corner = (radius + blur - inset).coerceAtLeast(0f)
            canvas.drawRoundRect(inset, inset, w - inset, h - inset, corner, corner, paint)
        }
        return picture
    }

    private companion object {
        const val DETAIL = 320f
    }
}

/** Everything drawn in [block] fades as one piece. */
internal fun DrawScope.faded(alpha: Double, block: DrawScope.() -> Unit) {
    if (alpha <= 0.002) return
    if (alpha >= 0.998) return block()
    val canvas: Canvas = drawContext.canvas
    canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { this.alpha = alpha.toFloat() })
    block()
    canvas.restore()
}
