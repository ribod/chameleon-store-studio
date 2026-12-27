package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.ribod.storestudio.runtime.mockup.drawBattery
import dev.ribod.storestudio.runtime.mockup.drawCellularSignal
import dev.ribod.storestudio.runtime.mockup.drawWifiSignal
import dev.ribod.storestudio.video.model.StatusBar
import dev.ribod.storestudio.video.model.StatusBarIcons

private const val WEIGHT = 550
private const val MEASURED = 100f // the text is laid out once at this size and scaled

/** The same bar as in the screenshots. */
internal fun DrawScope.statusBar(
    video: VideoPainter,
    bar: StatusBar,
    look: DeviceLook,
    screen: Rect,
    picture: ImageBitmap?,
) {
    val dp = look.dp(screen)
    val middle = screen.top + look.barCenter * dp
    val ink = when (bar.icons) {
        StatusBarIcons.LIGHT -> Color.White

        StatusBarIcons.DARK -> Color.Black

        StatusBarIcons.AUTO -> if (picture == null ||
            picture.isDark(look.barCenter * dp / screen.width)
        ) {
            Color.White
        } else {
            Color.Black
        }
    }
    bar.time?.let { time ->
        val font = video.project.font?.let(video.timeline::resolve)
        val style = TextStyle(
            fontSize = MEASURED.sp,
            fontFamily = font?.let { video.assets.font(it, WEIGHT) },
            fontWeight = FontWeight(WEIGHT),
        )
        val text = video.texts.measure(time, style, softWrap = false)
        withTransform({
            translate(screen.left + look.barMargin * dp, middle)
            scale(look.barText * dp / MEASURED, look.barText * dp / MEASURED, Offset.Zero)
        }) { drawText(text, ink, Offset(0f, -text.size.height / 2f)) }
    }
    var right = screen.right - look.barMargin * dp
    fun icon(width: Float, height: Float, draw: DrawScope.() -> Unit) {
        val area = Rect(
            Offset(right - width * dp, middle - height * dp / 2),
            Size(
                width * dp,
                height * dp,
            ),
        )
        inset(area.left, area.top, size.width - area.right, size.height - area.bottom, draw)
        right = area.left - 5 * dp
    }
    bar.battery?.let { icon(22f, 11f) { drawBattery(ink, it, bar.charging) } }
    bar.cellular?.let { icon(14f, 14f) { drawCellularSignal(ink, it) } }
    bar.wifi?.let { icon(15f, 15f) { drawWifiSignal(ink, it) } }
}

/** Looks at the screen where the time goes, [down] widths below its top. */
private fun ImageBitmap.isDark(down: Float): Boolean {
    val from = (width * 0.06f).toInt()
    val row = (width * down).toInt().coerceAtMost(height - 1)
    val line = toPixelMap(from, row, (width * 0.1f).toInt().coerceAtLeast(1), 1)
    val light = (0 until line.width).map { line[it, 0].luminance() }.average()
    return light < 0.35
}
