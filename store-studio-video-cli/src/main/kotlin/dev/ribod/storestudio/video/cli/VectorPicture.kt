package dev.ribod.storestudio.video.cli

import org.jetbrains.skia.Canvas
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.PaintStrokeJoin
import org.jetbrains.skia.Path
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.PathFillMode
import org.jetbrains.skia.Surface
import org.w3c.dom.Element
import java.io.File
import kotlin.math.roundToInt

/**
 * Turns a vector drawable into a large picture. What depends on a theme, and gradients, are
 * refused with the reason instead of being drawn wrong.
 */
internal class VectorPicture(private val file: File, private val color: (ResourceRef) -> String) {
    private fun Element.value(name: String): String? =
        getAttributeNS(ANDROID, name).ifEmpty { null }

    private fun Element.float(name: String, default: Float = 0f): Float {
        val text = value(name) ?: return default
        return text.removeSuffix("dp").removeSuffix("dip").toFloatOrNull()
            ?: refuse("$name is \"$text\"")
    }

    private fun refuse(why: String): Nothing =
        throw VideoException("${file.name} cannot be drawn: $why. Use a PNG or WebP picture")

    fun png(): ByteArray {
        val root = readXml(file)
        if (root.tagName != "vector") refuse("it is a <${root.tagName}> and not a vector")
        val width = root.float("viewportWidth")
        val height = root.float("viewportHeight")
        if (width <= 0 || height <= 0) refuse("it has no viewport")
        val scale = LONGEST / maxOf(width, height)
        val tint = root.value("tint")?.let(::argb)
        return Surface.makeRasterN32Premul(
            (width * scale).roundToInt().coerceAtLeast(1),
            (height * scale).roundToInt().coerceAtLeast(1),
        ).use { surface ->
            surface.canvas.scale(scale, scale)
            surface.canvas.group(root, root.float("alpha", 1f), tint)
            surface.makeImageSnapshot().use {
                checkNotNull(it.encodeToData(EncodedImageFormat.PNG)).bytes
            }
        }
    }

    private fun Canvas.group(element: Element, alpha: Float, tint: Int?) {
        val saved = save()
        val (px, py) = element.float("pivotX") to element.float("pivotY")
        translate(px + element.float("translateX"), py + element.float("translateY"))
        rotate(element.float("rotation"))
        scale(element.float("scaleX", 1f), element.float("scaleY", 1f))
        translate(-px, -py)
        element.children().forEach { child ->
            when (child.tagName) {
                "group" -> group(child, alpha, tint)
                "path" -> path(child, alpha, tint)
                "clip-path" -> clipPath(shape(child), antiAlias = true)
                else -> refuse("it uses <${child.tagName}>")
            }
        }
        restoreToCount(saved)
    }

    private fun shape(element: Element): Path {
        val data = element.value("pathData") ?: refuse("a path is empty")
        return try {
            Path.makeFromSVGString(data)
        } catch (_: IllegalArgumentException) {
            refuse("a path is not valid")
        }
    }

    private fun Canvas.path(element: Element, alpha: Float, tint: Int?) {
        if (element.children().isNotEmpty()) refuse("it uses gradients")
        if (TRIMS.any { element.value(it) != null }) refuse("it uses trimPath")
        val evenOdd = element.value("fillType") == "evenOdd"
        val path = shape(element).let {
            if (evenOdd) PathBuilder(it).setFillType(PathFillMode.EVEN_ODD).detach() else it
        }
        fun paint(name: String, opacity: String, change: Paint.() -> Unit) {
            val own = element.value(name)?.let(::argb) ?: return
            Paint().use { paint ->
                val visible = (own ushr 24) * alpha * element.float(opacity, 1f)
                val rgb = (tint ?: own) and 0xFFFFFF
                paint.color = (visible.roundToInt().coerceIn(0, 255) shl 24) or rgb
                paint.isAntiAlias = true
                paint.change()
                drawPath(path, paint)
            }
        }
        paint("fillColor", "fillAlpha") { mode = PaintMode.FILL }
        paint("strokeColor", "strokeAlpha") {
            mode = PaintMode.STROKE
            strokeWidth = element.float("strokeWidth")
            strokeCap = when (element.value("strokeLineCap")) {
                "round" -> PaintStrokeCap.ROUND
                "square" -> PaintStrokeCap.SQUARE
                else -> PaintStrokeCap.BUTT
            }
            strokeJoin = when (element.value("strokeLineJoin")) {
                "round" -> PaintStrokeJoin.ROUND
                "bevel" -> PaintStrokeJoin.BEVEL
                else -> PaintStrokeJoin.MITER
            }
        }
    }

    private fun argb(text: String): Int {
        val hex = SYSTEM[text] ?: fullColor(text) ?: ResourceRef.parse(text)?.let(color)
            ?: refuse("the colour \"$text\" depends on the theme")
        return dev.ribod.storestudio.video.model.parseColor(hex)!!.toInt()
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
        const val LONGEST = 1024f
        val TRIMS = listOf("trimPathStart", "trimPathEnd", "trimPathOffset")
        val SYSTEM = mapOf(
            "@android:color/white" to "#FFFFFF",
            "@android:color/black" to "#000000",
            "@android:color/transparent" to "#00000000",
        )
    }
}
