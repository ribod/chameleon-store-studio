package org.jetbrains.kotlinconf

import dev.ribod.storestudio.annotations.DeviceFamily
import dev.ribod.storestudio.annotations.StoreTarget
import dev.ribod.storestudio.videos.ClipDevice
import dev.ribod.storestudio.videos.ClipScreen
import dev.ribod.storestudio.videos.ClipScript
import dev.ribod.storestudio.videos.StoreVideoClip
import org.jetbrains.kotlinconf.app.ConferenceApp
import org.jetbrains.kotlinconf.app.ConferenceWatch

/** Saves a talk and finds it in the plan, on every device and language of `storeStudio { }`. */
@StoreVideoClip("plan", dark = true)
fun ClipScript.plan() {
    if (device == ClipDevice.WATCH) return watch()
    content { ConferenceApp() }
    waitFor("session_1")
    mark("agenda")
    hold(3.0)
    mark("open")
    tap("session_2")
    waitFor("save_session")
    hold(2.6)
    mark("save")
    tap("save_session")
    hold(2.2)
    goBack()
    mark("plan")
    tap("nav_plan")
    waitFor("plan_list")
    hold(6.0)
}

/** A watch has its own screens, so it has its own script with the same marks and names. */
private fun ClipScript.watch() {
    content { ConferenceWatch() }
    waitFor("session_2")
    mark("agenda")
    hold(3.0)
    mark("open")
    tap("session_2")
    hold(2.6)
    mark("save")
    tap("save_session")
    hold(3.0)
    mark("plan")
    hold(6.0)
}

/** Any other screen is written by its size. This one is a square watch. */
@StoreVideoClip(
    "plan-watch-square",
    dark = true,
    screen = ClipScreen(
        widthDp = 205,
        heightDp = 251,
        dpi = 320,
        pixels = 820,
        statusBarDp = 0,
        navigationBarDp = 0,
    ),
)
fun ClipScript.planOnSquareWatch() = watch()

/** Slower, with time to read what each step does. */
@StoreVideoClip(
    "guide",
    devices = [DeviceFamily.PHONE, DeviceFamily.DESKTOP],
    targets = [StoreTarget.PLAY_STORE],
    dark = true,
)
fun ClipScript.guide() {
    content { ConferenceApp() }
    waitFor("session_1")
    hold(6.5)
    tap("session_2")
    waitFor("save_session")
    hold(8.1)
    tap("save_session")
    hold(2.0)
    goBack()
    tap("nav_plan")
    waitFor("plan_list")
    hold(5.0)
}

/** Beside the list, on a large screen, there is nowhere to go back to. */
private fun ClipScript.goBack() {
    if (exists("back")) {
        tap("back")
        waitUntilGone("back")
    }
    hold(0.4)
}
