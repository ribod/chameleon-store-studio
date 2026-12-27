package dev.ribod.storestudio.videos

import dev.ribod.storestudio.annotations.DeviceFamily
import dev.ribod.storestudio.annotations.StoreTarget

/**
 * Devices an app is shown on. It is always Compose on Android that draws, so an app that looks
 * different on iOS or on a desktop has to be told which one it is, with [ClipScript.device]. The
 * system tells the app when it is on a watch, a television, a car or a headset, like on a real one.
 */
public enum class ClipDevice(
    /** Its name in the files and in the `frame` of a video. */
    public val id: String,
    internal val family: DeviceFamily,
    internal val target: StoreTarget? = null,
    internal val screen: Screen,
    internal val mode: String? = null,
) {
    PHONE("phone", DeviceFamily.PHONE, StoreTarget.PLAY_STORE, Screen()),

    // Leaves the space of the Dynamic Island
    IPHONE(
        "iphone",
        DeviceFamily.PHONE,
        StoreTarget.APP_STORE,
        Screen(440, 956, 480, statusBarDp = 59, navigationBarDp = 34),
    ),
    TABLET_7("tablet-7", DeviceFamily.TABLET_7, screen = Screen(600, 960, 320)),
    TABLET("tablet", DeviceFamily.TABLET, StoreTarget.PLAY_STORE, Screen(1280, 800, 320, 1920)),
    IPAD(
        "ipad",
        DeviceFamily.TABLET,
        StoreTarget.APP_STORE,
        Screen(1024, 1366, 320, 1536, navigationBarDp = 20),
    ),
    LAPTOP("laptop", DeviceFamily.DESKTOP, screen = bare(1280, 800, 1920), mode = "desk"),
    WATCH("watch", DeviceFamily.WATCH, screen = bare(227, 227, 908), mode = "watch"),
    TV("tv", DeviceFamily.TV, screen = bare(960, 540, 1920), mode = "television"),
    CAR("car", DeviceFamily.AUTO, screen = bare(1024, 600, 1920), mode = "car"),
    XR("xr", DeviceFamily.XR, screen = bare(1024, 640, 1920), mode = "vrheadset"),
    ;

    internal fun matches(devices: Array<DeviceFamily>, targets: Array<StoreTarget>): Boolean =
        (devices.isEmpty() || family in devices) &&
            (targets.isEmpty() || target == null || target in targets)
}

/** The clip is [pixels] wide whatever its [dpi], so zooms stay sharp. */
internal data class Screen(
    val widthDp: Int = 411,
    val heightDp: Int = 914,
    val dpi: Int = 420,
    val pixels: Int = 1440,
    val statusBarDp: Int = 28,
    val navigationBarDp: Int = 24,
    val fps: Int = 60,
    val transparent: Boolean = false,
) {
    fun with(changes: ClipScreen) = Screen(
        changes.widthDp.takeIf { it > 0 } ?: widthDp,
        changes.heightDp.takeIf { it > 0 } ?: heightDp,
        changes.dpi.takeIf { it > 0 } ?: dpi,
        changes.pixels.takeIf { it > 0 } ?: pixels,
        changes.statusBarDp.takeIf { it >= 0 } ?: statusBarDp,
        changes.navigationBarDp.takeIf { it >= 0 } ?: navigationBarDp,
        changes.fps,
        changes.transparent,
    )

    fun qualifiers(locale: String, device: ClipDevice?, dark: Boolean): String = listOfNotNull(
        "b+" + locale.replace('-', '+'),
        "w${widthDp}dp",
        "h${heightDp}dp",
        if (device == ClipDevice.WATCH) "round" else null,
        if (widthDp > heightDp) "land" else "port",
        device?.mode,
        if (dark) "night" else "notnight",
        "${dpi}dpi",
    ).joinToString("-")
}

/** A screen without bars of the system. */
private fun bare(width: Int, height: Int, pixels: Int) =
    Screen(width, height, 320, pixels, statusBarDp = 0, navigationBarDp = 0)
