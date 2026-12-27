package dev.ribod.storestudio.runtime.mockup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Renders the mock status bar with pure vector icons and marketing time typography. Elements whose
 * style value is `null` are omitted and take no space.
 */
@Composable
internal fun StatusBarContent(
    style: StatusBarStyle,
    isIosStyle: Boolean,
    modifier: Modifier = Modifier,
) {
    if (style is StatusBarStyle.None) return

    val iconColor = if (style.darkIcons) Color.Black else Color.White
    // iOS: larger clock and glyphs, cellular first; Android: Wi-Fi first
    val iconSize = if (isIosStyle) 16.dp else 15.dp
    val batteryWidth = if (isIosStyle) 24.dp else 22.dp
    val batteryHeight = if (isIosStyle) 12.dp else 11.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (isIosStyle) 28.dp else 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        style.time?.let {
            Text(
                text = it,
                color = iconColor,
                fontSize = if (isIosStyle) 15.sp else 14.sp,
                fontWeight = if (isIosStyle) FontWeight.SemiBold else FontWeight.Medium,
            )
        }
        Spacer(Modifier.weight(1f))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val cellular = style.cellular
            val wifi = style.wifi
            val battery = style.battery
            if (isIosStyle) {
                if (cellular != null) {
                    Canvas(Modifier.size(iconSize)) { drawCellularSignal(iconColor, cellular) }
                }
                if (wifi != null) {
                    Canvas(Modifier.size(iconSize)) { drawWifiSignal(iconColor, wifi) }
                }
            } else {
                if (wifi != null) {
                    Canvas(Modifier.size(iconSize)) { drawWifiSignal(iconColor, wifi) }
                }
                if (cellular != null) {
                    Canvas(Modifier.size(iconSize)) { drawCellularSignal(iconColor, cellular) }
                }
            }
            if (battery != null) {
                Canvas(Modifier.size(batteryWidth, batteryHeight)) {
                    drawBattery(iconColor, battery, style.charging)
                }
            }
        }
    }
}
