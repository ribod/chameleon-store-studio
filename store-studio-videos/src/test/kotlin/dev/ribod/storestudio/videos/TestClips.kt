package dev.ribod.storestudio.videos

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import dev.ribod.storestudio.annotations.DeviceFamily
import dev.ribod.storestudio.annotations.StoreTarget

@StoreVideoClip(
    "app",
    locales = ["en-US"],
    screen = ClipScreen(100, 200, 160, pixels = 200, fps = 10),
)
fun ClipScript.app() {
    content {
        var moved by remember { mutableStateOf(false) }
        Box(Modifier.fillMaxSize().background(Color.Red)) {
            Box(
                Modifier.windowInsetsPadding(WindowInsets.statusBars)
                    .offset(y = if (moved) 100.dp else 0.dp).size(50.dp)
                    .background(Color.Blue).testTag("button").clickable { moved = true },
            )
        }
    }
    waitFor("button")
    hold(1.0)
    mark("tap")
    tap("button")
    hold(1.0)
}

@StoreVideoClip(
    "art",
    locales = ["en-US"],
    screen = ClipScreen(100, 100, 160, pixels = 100, fps = 10, transparent = true),
)
internal fun ClipScript.art() {
    content { Box(Modifier.size(50.dp).background(Color.Green.copy(alpha = 0.5f))) }
    hold(0.3)
}

/** The app runs in a world of its own, and only the properties of the system are shared with it. */
@StoreVideoClip("on", locales = ["en-US"], dark = true, screen = ClipScreen(pixels = 100))
fun ClipScript.on() {
    content {
        val seen = LocalConfiguration.current
        val night = seen.uiMode and Configuration.UI_MODE_NIGHT_MASK
        System.setProperty(
            "seen.${device!!.id}",
            listOf(
                seen.screenWidthDp,
                seen.uiMode and Configuration.UI_MODE_TYPE_MASK,
                seen.isScreenRound,
                night == Configuration.UI_MODE_NIGHT_YES,
            ).joinToString(),
        )
    }
    hold(0.02)
}

@StoreVideoClip(
    "windows",
    locales = ["en-US"],
    screen = ClipScreen(200, 200, 160, pixels = 200, fps = 10),
)
fun ClipScript.windows() {
    content {
        Box(Modifier.fillMaxSize().background(Color.White))
        Popup(offset = IntOffset(10, 150)) { Box(Modifier.size(20.dp).testTag("menu")) }
        Dialog(onDismissRequest = {}) {
            Box(Modifier.size(40.dp).background(Color.Red).testTag("dialog"))
        }
    }
    hold(0.5)
}

@StoreVideoClip("language", devices = [DeviceFamily.WATCH], locales = ["es-419"])
fun ClipScript.language() {
    content { System.setProperty("seen.language", "$locale ${LocaleList.getDefault()[0]}") }
    hold(0.02)
}

@StoreVideoClip(
    "apple",
    devices = [DeviceFamily.PHONE, DeviceFamily.TABLET, DeviceFamily.DESKTOP],
    targets = [StoreTarget.APP_STORE],
    locales = ["en-US"],
    screen = ClipScreen(pixels = 100),
)
fun ClipScript.apple() {
    content { Box(Modifier.size(10.dp)) }
    hold(0.02)
}

@StoreVideoClip(
    "play",
    devices = [DeviceFamily.PHONE, DeviceFamily.TABLET],
    targets = [StoreTarget.PLAY_STORE],
    locales = ["en-US"],
    screen = ClipScreen(pixels = 100),
)
fun ClipScript.play() {
    content { Box(Modifier.size(10.dp)) }
    hold(0.02)
}
