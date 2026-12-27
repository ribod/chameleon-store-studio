package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import dev.ribod.storestudio.video.model.DeviceFrame

/**
 * Measures of a frame, in dp of its screen. [side] is the short side of the screen of a phone or a
 * tablet, which may lie down, and the width of the one of a computer.
 */
internal class DeviceLook(
    val side: Float,
    val bezel: Float,
    val corner: Float,
    val thickness: Float,
    /** Bar of a window, above the screen. */
    val header: Float = 0f,
    val barCenter: Float = 0f,
    val barText: Float = 14f,
    val barMargin: Float = 26f,
    /** Its measures follow the width of the screen, and it has no status bar of a phone. */
    val computer: Boolean = false,
    /** What sticks out at the sides and under the screen, in dp. */
    val beside: Float = 0f,
    val below: Float = 0f,
) {
    /** Width of a screen of this [aspect], as a fraction of the [canvas], when all of it fits. */
    fun widest(canvas: Size, aspect: Float): Double {
        // In widths of the screen
        val dp = (if (computer || aspect >= 1) 1f else aspect) / side
        val around = 2 * dp * maxOf(bezel, beside)
        val above = 2 * dp * maxOf(bezel + header, bezel + below)
        return minOf(1.0 / (1 + around), canvas.height / canvas.width / (aspect + above) * 1.0)
    }

    /** Canvas pixels of one dp. */
    fun dp(screen: Rect): Float =
        (if (computer) screen.width else minOf(screen.width, screen.height)) / side
}

private val PhoneLook =
    DeviceLook(411f, bezel = 14.27f, corner = 45.67f, thickness = 17.13f, barCenter = 14.385f)
private val IphoneLook = DeviceLook(
    440f,
    bezel = 11f,
    corner = 60f,
    thickness = 17f,
    barCenter = ISLAND_TOP + ISLAND_HEIGHT / 2,
    barText = 17f,
    barMargin = 46f,
)
private val TabletLook =
    DeviceLook(800f, bezel = 26f, corner = 20f, thickness = 14f, barCenter = 14f)
private val IpadLook =
    DeviceLook(1024f, bezel = 28f, corner = 24f, thickness = 14f, barCenter = 14f)
private val LaptopLook =
    DeviceLook(
        1280f,
        bezel = 22f,
        corner = 10f,
        thickness = 0f,
        computer = true,
        beside = 114f,
        below = 24f,
    )
private val WindowLook =
    DeviceLook(1280f, bezel = 0f, corner = 12f, thickness = 0f, header = 38f, computer = true)
private val BrowserLook =
    DeviceLook(1280f, bezel = 0f, corner = 12f, thickness = 0f, header = 52f, computer = true)
private val SmallTabletLook =
    DeviceLook(600f, bezel = 24f, corner = 20f, thickness = 14f, barCenter = 14f)
private val WatchLook =
    DeviceLook(227f, bezel = 12f, corner = 113.5f, thickness = 16f, computer = true)
private val SquareWatchLook =
    DeviceLook(205f, bezel = 9f, corner = 38f, thickness = 16f, computer = true)
private val TvLook =
    DeviceLook(
        960f,
        bezel = 8f,
        corner = 3f,
        thickness = 6f,
        computer = true,
        below = 46f,
    )
private val CarLook =
    DeviceLook(1024f, bezel = 20f, corner = 18f, thickness = 0f, computer = true)
private val XrLook =
    DeviceLook(1024f, bezel = 0f, corner = 32f, thickness = 0f, computer = true)
private val BareLook =
    DeviceLook(411f, bezel = 0f, corner = 24f, thickness = 0f, barCenter = 14.385f)

internal val DeviceFrame.look: DeviceLook
    get() = when (this) {
        DeviceFrame.PHONE -> PhoneLook
        DeviceFrame.IPHONE -> IphoneLook
        DeviceFrame.TABLET -> TabletLook
        DeviceFrame.IPAD -> IpadLook
        DeviceFrame.LAPTOP -> LaptopLook
        DeviceFrame.WINDOW -> WindowLook
        DeviceFrame.BROWSER -> BrowserLook
        DeviceFrame.TABLET_7 -> SmallTabletLook
        DeviceFrame.WATCH -> WatchLook
        DeviceFrame.WATCH_SQUARE -> SquareWatchLook
        DeviceFrame.TV -> TvLook
        DeviceFrame.CAR -> CarLook
        DeviceFrame.XR -> XrLook
        DeviceFrame.NONE, DeviceFrame.AUTO -> BareLook
    }

private const val ISLAND_TOP = 11f
private const val ISLAND_HEIGHT = 36f
private const val ISLAND_WIDTH = 126f
private val Ink = Color(0xFF07080A)

/** The camera, which stays on the same edge of the phone when it lies down. */
internal fun DrawScope.camera(frame: DeviceFrame, screen: Rect, dp: Float) {
    val lying = screen.width > screen.height
    fun fromTop(center: Float) = if (lying) {
        Offset(screen.left + center * dp, screen.center.y)
    } else {
        Offset(screen.center.x, screen.top + center * dp)
    }
    when (frame) {
        DeviceFrame.PHONE -> drawCircle(Ink, 8.1f * dp, fromTop(PhoneLook.barCenter))

        DeviceFrame.IPHONE -> {
            val center = fromTop(IphoneLook.barCenter)
            val long = ISLAND_WIDTH * dp
            val short = ISLAND_HEIGHT * dp
            val size = if (lying) Size(short, long) else Size(long, short)
            val place = Offset(center.x - size.width / 2, center.y - size.height / 2)
            drawPath(roundRect(Rect(place, size), short / 2), Ink)
        }

        else -> Unit
    }
}

/** The bar of a window over [screen]: three buttons and, in a browser, the place of the address. */
internal fun DrawScope.windowBar(frame: DeviceFrame, screen: Rect, dp: Float) {
    val look = frame.look
    val height = look.header * dp
    val bar = Rect(screen.left, screen.top - height, screen.right, screen.top)
    drawPath(cornered(bar, top = look.corner * dp, bottom = 0f), Color(0xFFE6E8EC))
    listOf(0xFFFF5F57, 0xFFFEBC2E, 0xFF28C840).forEachIndexed { i, color ->
        drawCircle(Color(color), 6 * dp, Offset(bar.left + (22 + 20 * i) * dp, bar.center.y))
    }
    if (frame == DeviceFrame.BROWSER) {
        val field = Rect(
            bar.left + bar.width * 0.25f,
            bar.top + 11 * dp,
            bar.right - bar.width * 0.25f,
            bar.bottom - 11 * dp,
        )
        drawPath(roundRect(field, field.height / 2), Color.White)
    }
}

/** The part of a laptop with the keyboard, seen from the front. */
internal fun DrawScope.laptopBase(body: Rect, dp: Float) {
    val base = Rect(
        body.left - 92 * dp,
        body.bottom - 1 * dp,
        body.right + 92 * dp,
        body.bottom + 24 * dp,
    )
    val metal = Brush.verticalGradient(
        listOf(Color(0xFFD9DCE1), Color(0xFFB4B9C1), Color(0xFF7C828C)),
        base.top,
        base.bottom,
    )
    drawPath(cornered(base, top = 3 * dp, bottom = 18 * dp), metal)
    val notch = Rect(base.center.x - 80 * dp, base.top, base.center.x + 80 * dp, base.top + 8 * dp)
    drawPath(cornered(notch, top = 0f, bottom = 8 * dp), Color(0xFF9298A2))
}

internal fun cornered(rect: Rect, top: Float, bottom: Float): Path = Path().apply {
    val (above, below) = CornerRadius(top) to CornerRadius(bottom)
    addRoundRect(RoundRect(rect, above, above, below, below))
}
