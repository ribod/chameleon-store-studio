package dev.ribod.storestudio.videos

import dev.ribod.storestudio.annotations.DeviceFamily
import dev.ribod.storestudio.annotations.StoreTarget

/**
 * Marks a function that says what happens in a clip of a video. `storeVideoClips` records it on
 * every device and in every language of `storeStudio { }`:
 *
 * ```
 * @StoreVideoClip("checkout", dark = true)
 * fun ClipScript.checkout() {
 *     content { App() }
 *     waitFor("pay")
 *     mark("ready")
 *     hold(1.5)
 *     tap("pay")
 * }
 * ```
 *
 * It is a top-level function in `src/videos/kotlin`, a folder that never travels inside the app.
 * Each clip is `<id>-<device>-<locale>.mov`, and a video finds it with
 * `"clips/<id>-{device}-{locale}.mov"`.
 *
 * @property id Name of the clip.
 * @property devices Only these families, of the devices of the project. All of them if empty.
 * @property targets Only these stores, of the devices of the project. All of them if empty.
 * @property locales Only these, of the languages of the project. All of them if empty.
 * @property dark Whether the system is in dark theme.
 * @property screen What changes in the screen of the device, or a screen of your own.
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
public annotation class StoreVideoClip(
    val id: String,
    val devices: Array<DeviceFamily> = [],
    val targets: Array<StoreTarget> = [],
    val locales: Array<String> = [],
    val dark: Boolean = false,
    val screen: ClipScreen = ClipScreen(),
)

/**
 * The screen of a clip. What is not said is the one of the device. With a [widthDp] and a [heightDp]
 * it is not any device: it is recorded once for each language, in `<id>-<locale>.mov`.
 *
 * @property pixels Width of the clip, whatever its [dpi]. Larger is sharper in a zoom, and slower.
 * @property statusBarDp Space the app leaves for the bars of the system, which are not drawn.
 * @property transparent Leaves what is not painted transparent, for art that goes over other things.
 */
@Target()
@Retention(AnnotationRetention.RUNTIME)
public annotation class ClipScreen(
    val widthDp: Int = 0,
    val heightDp: Int = 0,
    val dpi: Int = 0,
    val pixels: Int = 0,
    val fps: Int = 60,
    val statusBarDp: Int = -1,
    val navigationBarDp: Int = -1,
    val transparent: Boolean = false,
)
