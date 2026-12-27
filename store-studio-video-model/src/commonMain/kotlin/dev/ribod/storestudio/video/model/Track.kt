package dev.ribod.storestudio.video.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Something that is on the video from [start] until [end]. */
public interface TimedItem {
    public val id: String
    public val start: Double
    public val end: Double
}

/** Tracks paint in the order of the file: the first one is at the back. */
@Serializable
public sealed interface Track {
    public val id: String
    public val items: List<TimedItem>
}

@Serializable
@SerialName("media")
public data class MediaTrack(override val id: String, override val items: List<MediaItem>) : Track

/** A colour, a gradient, an image or a clip. It fills the canvas unless it has a [box]. */
@Serializable
public data class MediaItem(
    override val id: String,
    override val start: Double,
    override val end: Double,
    val color: String? = null,
    /** Gradient from the top left to the bottom right. */
    val colors: List<String>? = null,
    /** What the [colors] do. */
    val motion: MediaMotion = MediaMotion.STILL,
    /**
     * Any moving picture, written in SkSL. It receives `float2 size`, `float time` (seconds since the
     * start of the item) and the first three [colors] as `half4 color1`, `color2`, `color3`.
     */
    val shader: String? = null,
    val image: Localized<String>? = null,
    val clip: String? = null,
    val from: ClipTime = ClipTime.Zero,
    val speed: Double = 1.0,
    val box: Rect? = null,
    val opacity: Double = 1.0,
    /** Slow zoom over the whole item: 0.1 ends 10% larger. */
    val drift: Double = 0.0,
    val enter: MediaEnter = MediaEnter.CUT,
    val enterLength: Double = 0.4,
) : TimedItem

@Serializable
public enum class MediaMotion {
    @SerialName("still")
    STILL,

    /** Moving folds of cloth between the first two colours. */
    @SerialName("folds")
    FOLDS,

    /** Layers of soft hills that slide at different speeds. */
    @SerialName("waves")
    WAVES,

    /** Blurred spots of light that drift and mix. */
    @SerialName("aurora")
    AURORA,

    /** A field of dots with a wave of size running through it. */
    @SerialName("dots")
    DOTS,

    /** A floor of lines that comes towards the viewer. */
    @SerialName("grid")
    GRID,

    /** Points that fly out from the centre. */
    @SerialName("stars")
    STARS,

    /** Soft circles that rise. */
    @SerialName("bubbles")
    BUBBLES,

    /** Wedges of light that turn around the centre. */
    @SerialName("rays")
    RAYS,
}

@Serializable
public enum class MediaEnter {
    @SerialName("cut")
    CUT,

    @SerialName("fade")
    FADE,

    /** Closes in from the edges towards the centre. */
    @SerialName("circle")
    CIRCLE,
}

/** A device that shows clips, one after another. */
@Serializable
@SerialName("device")
public data class DeviceTrack(
    override val id: String,
    override val items: List<ScreenItem>,
    val camera: List<CameraKey> = emptyList(),
    val frame: DeviceFrame = DeviceFrame.AUTO,
    /**
     * How much of the canvas the whole device may take, from 0 to 1. With it, a camera `size` of 1
     * is the device as large as it fits, so the same movements work for every device and format.
     */
    val fit: Double? = null,
    /** How much the phone sways on its own. 0 keeps it still. */
    val sway: Double = 1.0,
    /** Beats per minute of a soft pulse that follows the music. */
    val beat: Double? = null,
    /** Draws the hole of the front camera. */
    val hole: Boolean = true,
    /** How much light the glass reflects, from 0 to 1. It slides as the device turns. */
    val glare: Double = 0.0,
    /** Draws a clean status bar. Without it the clip shows whatever it has there. */
    val statusBar: StatusBar? = null,
) : Track

/** What surrounds the screen. The screen always keeps the shape of the clip. */
@Serializable
public enum class DeviceFrame {
    /** The frame of the device the clip was recorded on, or a phone when it does not say. */
    @SerialName("auto")
    AUTO,

    /** An Android phone, with a round camera hole. */
    @SerialName("phone")
    PHONE,

    /** A phone with a pill for the camera. */
    @SerialName("iphone")
    IPHONE,

    /** An Android tablet, upright or lying down. */
    @SerialName("tablet")
    TABLET,

    /** A compact Android tablet. */
    @SerialName("tablet-7")
    TABLET_7,

    @SerialName("ipad")
    IPAD,

    /** The screen of a laptop with its base below. */
    @SerialName("laptop")
    LAPTOP,

    /** A window of a computer, with its title bar. */
    @SerialName("window")
    WINDOW,

    /** A window with the address bar of a browser. */
    @SerialName("browser")
    BROWSER,

    /** A round watch with its strap. The clip is square and its corners are not seen. */
    @SerialName("watch")
    WATCH,

    /** A watch with a rectangular screen. */
    @SerialName("watch-square")
    WATCH_SQUARE,

    /** A television on its stand. */
    @SerialName("tv")
    TV,

    /** The screen in the middle of a dashboard. */
    @SerialName("car")
    CAR,

    /** A panel that floats in the room, as glasses and headsets show it. */
    @SerialName("xr")
    XR,

    /** Only the screen, with soft corners. */
    @SerialName("none")
    NONE,
}

/** The bar at the top of the phone. An element without a value is not drawn. */
@Serializable
public data class StatusBar(
    val time: String? = "9:41",
    /** Signal from 0 to 4. */
    val wifi: Int? = 4,
    /** Signal from 0 to 4. */
    val cellular: Int? = 4,
    /** Charge from 0 to 100. */
    val battery: Int? = 100,
    val charging: Boolean = false,
    val icons: StatusBarIcons = StatusBarIcons.AUTO,
)

@Serializable
public enum class StatusBarIcons {
    /** Black or white, whichever reads better over the screen of that moment. */
    @SerialName("auto")
    AUTO,

    @SerialName("light")
    LIGHT,

    @SerialName("dark")
    DARK,
}

@Serializable
public data class ScreenItem(
    override val id: String,
    override val start: Double,
    override val end: Double,
    val clip: String,
    val from: ClipTime = ClipTime.Zero,
    val speed: Double = 1.0,
) : TimedItem

/** Where the phone goes at [at]. A missing value keeps the previous one. */
@Serializable
public data class CameraKey(
    val id: String,
    val at: Double,
    val ease: Ease = Ease.SPRING,
    val length: Double = 0.85,
    /** Width of the screen, as a fraction of the canvas. */
    val size: Double? = null,
    val x: Double? = null,
    val y: Double? = null,
    val yaw: Double? = null,
    val pitch: Double? = null,
    val roll: Double? = null,
    /** The part of the screen placed at [x], [y]. The whole screen by default. */
    val focus: ZoneRef? = null,
)

/** Pieces of the screen that rise off the phone. */
@Serializable
@SerialName("lift")
public data class LiftTrack(
    override val id: String,
    override val items: List<LiftItem>,
    val device: String? = null,
) : Track

@Serializable
public data class LiftItem(
    override val id: String,
    override val start: Double,
    override val end: Double,
    val zone: ZoneRef,
    val scale: Double = 1.16,
    /** Corner radius, as a fraction of the screen width. */
    val radius: Double = 0.058,
    /** Extra movement, as a fraction of the screen height. */
    val dy: Double = 0.0,
) : TimedItem

/** Shows where the person taps. */
@Serializable
@SerialName("tap")
public data class TapTrack(
    override val id: String,
    override val items: List<TapItem>,
    val device: String? = null,
) : Track

@Serializable
public data class TapItem(
    override val id: String,
    override val start: Double,
    override val end: Double,
    val zone: ZoneRef,
    val style: TapStyle = TapStyle.HALO,
    val color: String = "#3F7BFF",
    /** Corner radius, as a fraction of the screen width. Fully round by default. */
    val radius: Double? = null,
) : TimedItem

@Serializable
public enum class TapStyle {
    /** A ring around the element, with a pulse that grows. */
    @SerialName("halo")
    HALO,

    /** A fingertip that presses at the end of the item. */
    @SerialName("finger")
    FINGER,
}

@Serializable
@SerialName("text")
public data class TextTrack(override val id: String, override val items: List<TextItem>) : Track

@Serializable
public data class TextItem(
    override val id: String,
    override val start: Double,
    override val end: Double,
    val text: Localized<String>,
    val font: Localized<String>? = null,
    /** Letter height, as a fraction of the canvas width. */
    val size: Double = 0.0815,
    val weight: Int = 780,
    val color: String = "#FFFFFF",
    /** Centre of the text block, as a fraction of the canvas height. */
    val y: Double = 0.12,
    /** Middle of the block, or its left edge with `"align": "left"`, as a fraction of the width. */
    val x: Double = 0.5,
    val align: TextAlign = TextAlign.CENTER,
    val shadow: Boolean = true,
    /** Widest a line may be, as a fraction of the width. Longer ones break on their own. */
    val width: Double? = null,
    /** Gradient of the letters, from left to right, in place of [color]. */
    val colors: List<String>? = null,
    /** Draws only the edge of the letters. Its thickness, as a fraction of [size]. */
    val outline: Double? = null,
    /** A band that is painted behind the text while it enters. */
    val highlight: String? = null,
    /** Counts up to the numbers in the text during these seconds. */
    val count: Double? = null,
    val enter: TextEnter = TextEnter.WORD_RISE,
    val exit: TextExit = TextExit.FADE,
) : TimedItem

@Serializable
public enum class TextAlign {
    @SerialName("center")
    CENTER,

    @SerialName("left")
    LEFT,
}

@Serializable
public enum class TextEnter {
    @SerialName("cut")
    CUT,

    /** Letter by letter, as if somebody was typing. */
    @SerialName("type")
    TYPE,

    /** Each letter falls into place. */
    @SerialName("letters")
    LETTERS,

    /** Starts large and settles. */
    @SerialName("zoom")
    ZOOM,

    /** Comes from the side. */
    @SerialName("slide")
    SLIDE,

    @SerialName("fade")
    FADE,

    @SerialName("rise")
    RISE,

    @SerialName("word-rise")
    WORD_RISE,
}

@Serializable
public enum class TextExit {
    @SerialName("cut")
    CUT,

    @SerialName("fade")
    FADE,
}

/** Vector shapes that share one space and move together, such as the pieces of a logo. */
@Serializable
@SerialName("shape")
public data class ShapeTrack(
    override val id: String,
    override val items: List<ShapeItem>,
    /** Width and height of the space the paths are written in. */
    val viewport: List<Double>,
    val camera: List<CameraKey> = emptyList(),
) : Track

@Serializable
public data class ShapeItem(
    override val id: String,
    override val start: Double,
    override val end: Double,
    /** The same text as `pathData` in Android or `d` in SVG. */
    val path: String,
    val color: String = "#FFFFFF",
    val enter: ShapeEnter = ShapeEnter.CUT,
    val enterLength: Double = 0.26,
    /** The point it grows from. By default the centre, or the bottom for `grow-up`. */
    val pivot: List<Double>? = null,
) : TimedItem

@Serializable
public enum class ShapeEnter {
    @SerialName("cut")
    CUT,

    @SerialName("fade")
    FADE,

    @SerialName("grow")
    GROW,

    @SerialName("grow-up")
    GROW_UP,
}

/** Short celebrations. */
@Serializable
@SerialName("effect")
public data class EffectTrack(override val id: String, override val items: List<EffectItem>) :
    Track

@Serializable
public data class EffectItem(
    override val id: String,
    override val start: Double,
    override val end: Double,
    val style: EffectStyle,
    val colors: List<String>,
    /** Where it begins, as fractions of the canvas. */
    val x: Double = 0.5,
    val y: Double = 0.5,
    /** Length of a piece of confetti, or thickness of a ring, as a fraction of the width. */
    val size: Double? = null,
    /** Shapes of the confetti. Small rectangles by default. */
    val paths: List<String> = emptyList(),
) : TimedItem

@Serializable
public enum class EffectStyle {
    @SerialName("confetti")
    CONFETTI,

    /** Two rings that grow and fade. */
    @SerialName("rings")
    RINGS,
}

@Serializable
@SerialName("audio")
public data class AudioTrack(override val id: String, override val items: List<AudioItem>) : Track

@Serializable
public data class AudioItem(
    override val id: String,
    override val start: Double,
    override val end: Double,
    val src: Localized<String>,
    val from: Double = 0.0,
    val volume: Double = 1.0,
    val fadeIn: Double = 0.0,
    val fadeOut: Double = 0.0,
) : TimedItem
