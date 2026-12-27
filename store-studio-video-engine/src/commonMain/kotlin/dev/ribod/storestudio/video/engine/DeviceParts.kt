package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import dev.ribod.storestudio.video.model.DeviceFrame

internal val DeviceFrame.isWatch: Boolean
    get() = this == DeviceFrame.WATCH || this == DeviceFrame.WATCH_SQUARE

/** The strap and the crown, behind the [body] of a watch. */
internal fun DrawScope.strap(body: Rect, dp: Float) {
    val half = body.width * 0.33f
    val length = 118 * dp
    val inside = body.height * 0.2f
    val band = Brush.horizontalGradient(
        listOf(Color(0xFF17191D), Color(0xFF30343B), Color(0xFF17191D)),
        body.center.x - half,
        body.center.x + half,
    )
    for (side in listOf(-1f, 1f)) {
        val edge = if (side < 0) body.top else body.bottom
        val strap = Path().apply {
            moveTo(body.center.x - half, edge - side * inside)
            lineTo(body.center.x + half, edge - side * inside)
            lineTo(body.center.x + half * 0.8f, edge + side * length)
            lineTo(body.center.x - half * 0.8f, edge + side * length)
            close()
        }
        drawPath(strap, band)
    }
    val crown = Rect(
        body.right - 3 * dp,
        body.center.y - 13 * dp,
        body.right + 8 * dp,
        body.center.y + 13 * dp,
    )
    drawPath(roundRect(crown, 4 * dp), Color(0xFF8A919B))
}

/** The feet of a television. */
internal fun DrawScope.stand(body: Rect, dp: Float) {
    val metal = Brush.verticalGradient(
        listOf(Color(0xFF3A3F47), Color(0xFF15171A)),
        body.bottom,
        body.bottom + 46 * dp,
    )
    for (side in listOf(-1f, 1f)) {
        val x = body.center.x + side * body.width * 0.32f
        val foot = Path().apply {
            moveTo(x - 9 * dp, body.bottom - 4 * dp)
            lineTo(x + 9 * dp, body.bottom - 4 * dp)
            lineTo(x + side * 34 * dp + 9 * dp, body.bottom + 38 * dp)
            lineTo(x + side * 34 * dp - 9 * dp, body.bottom + 38 * dp)
            close()
        }
        drawPath(foot, metal)
    }
}

/** The light on the edge of a panel that floats in a room. */
internal fun DrawScope.panelEdge(screen: Rect, corner: Float, dp: Float) {
    val light = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.08f)),
        screen.top,
        screen.bottom,
    )
    drawPath(
        roundRect(screen, corner),
        light,
        style = androidx.compose.ui.graphics.drawscope.Stroke(2.4f * dp),
    )
    val bar = Offset(screen.center.x, screen.bottom + 26 * dp)
    val handle = Rect(bar.x - 70 * dp, bar.y - 4 * dp, bar.x + 70 * dp, bar.y + 4 * dp)
    drawPath(roundRect(handle, 4 * dp), Color.White.copy(alpha = 0.7f))
}
