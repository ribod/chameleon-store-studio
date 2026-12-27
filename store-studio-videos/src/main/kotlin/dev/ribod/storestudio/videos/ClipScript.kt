package dev.ribod.storestudio.videos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Insets
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration
import java.util.Collections
import java.util.WeakHashMap

/**
 * What happens in a clip. Time only moves here, one frame at a time, so a slow computer records the
 * same clip as a fast one. A tag is the `testTag` of an element or a regular expression for it.
 */
public class ClipScript internal constructor(
    private val rule: ComposeTestRule,
    private val activity: ComponentActivity,
    clip: Clip,
    private val out: File,
    ffmpeg: String,
) : AutoCloseable {
    /** To look for elements and make any other gesture. */
    public val compose: SemanticsNodeInteractionsProvider get() = rule

    /** What it is recorded on. A clip with a screen of its own is on none. */
    public val device: ClipDevice? = clip.device

    /** Language it is recorded in, for example `es-MX`. */
    public val locale: String = clip.locale

    private val screen = clip.screen
    private val decor = activity.window.decorView
    private val scale = screen.pixels.toFloat() / decor.width
    private val bitmap = Bitmap.createBitmap(
        screen.pixels / 2 * 2,
        (decor.height * scale).toInt() / 2 * 2,
        Bitmap.Config.ARGB_8888,
    )
    private val file = ClipFile(out, ffmpeg, bitmap, screen.fps, screen.transparent)
    private val notes = ClipNotes(device?.id)
    private val followed = LinkedHashMap<String, Followed>()
    private val withInsets: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private var frame = 0
    private var millis = 0L

    /** Milliseconds recorded so far, for the clock of the app. */
    public val elapsedMillis: Long get() = millis

    public fun content(content: @Composable () -> Unit) {
        rule.runOnUiThread {
            activity.actionBar?.hide()
            activity.enableEdgeToEdge()
            if (screen.transparent) decor.setBackgroundColor(Color.TRANSPARENT)
            activity.setContent(content = content)
        }
        advance(0)
    }

    /** Names this instant, to use it as the `from` of a video. */
    public fun mark(name: String): Unit = notes.mark(name, second())

    /** Records [seconds] without touching anything. */
    public fun hold(seconds: Double): Unit = repeat((seconds * screen.fps).toInt()) { record() }

    /** Records until the element appears. */
    public fun waitFor(tag: String): Unit = until("\"$tag\" to appear") { exists(tag) }

    public fun waitUntilGone(tag: String): Unit = until("\"$tag\" to go") { !exists(tag) }

    public fun tap(tag: String) {
        compose.onAllNodes(tagged(tag)).onFirst().performClick()
    }

    /** Drags the list like a finger does until the whole element is above the bottom of the screen. */
    public fun scrollTo(tag: String) {
        val list = compose.onAllNodes(scrollsDown).onLast()
        val full = decor.height * SCREENS_PER_SECOND / screen.fps
        val ramp = screen.fps / 3
        fun drag(speed: Float) {
            list.performTouchInput { moveBy(Offset(0f, -speed), delayMillis = 0) }
            record()
        }
        list.performTouchInput { down(center) }
        for (i in 1..ramp) drag(full * i / ramp)
        val limit = frame + WAIT_SECONDS * screen.fps
        while (nodes(tagged(tag)).none { it.boundsInWindow.bottom < decor.height * 0.9f }) {
            check(frame < limit) { "Scrolled for $WAIT_SECONDS s without reaching \"$tag\"" }
            drag(full)
        }
        // It slows down by itself, so letting go does not throw the list
        for (i in ramp downTo 0) drag(full * i / ramp)
        hold(0.1)
        list.performTouchInput { up() }
    }

    public fun exists(tag: String): Boolean = nodes(tagged(tag)).isNotEmpty()

    /** Names the place that holds all of [tags], with [paddingDp] around them. */
    public fun follow(name: String, vararg tags: String, paddingDp: Int = 0): Unit =
        follow(name, *Array(tags.size) { tagged(tags[it]) }, paddingDp = paddingDp)

    /** The same for elements without a tag, for example `hasText("Total")`. */
    public fun follow(name: String, vararg elements: SemanticsMatcher, paddingDp: Int = 0) {
        followed[name] = Followed(elements.toList(), paddingDp)
    }

    private fun until(what: String, done: () -> Boolean) {
        val limit = frame + WAIT_SECONDS * screen.fps
        while (!done()) {
            check(frame < limit) {
                val picture = File(out.parentFile, "${out.nameWithoutExtension}-stuck.png")
                picture.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                val tags = nodes(anyTag).map { it.config[SemanticsProperties.TestTag] }
                "Waited $WAIT_SECONDS s for $what. On screen: $tags. See $picture"
            }
            record()
            // Databases and files answer in real time, not with the clock of the clip
            Thread.sleep(REAL_MILLIS)
        }
    }

    private fun record() {
        val next = (frame + 1) * 1000L / screen.fps
        advance(next - millis)
        draw()
        file.write(bitmap)
        val now = second()
        nodes(anyTag).forEach { place(it.config[SemanticsProperties.TestTag], now, it.bounds()) }
        followed.forEach { (name, it) ->
            val found = it.elements.map { element ->
                nodes(element).ifEmpty { return@forEach }
            }
            val all = found.flatten().map { node -> node.bounds() }.reduce { a, b ->
                Rect(
                    minOf(a.left, b.left),
                    minOf(a.top, b.top),
                    maxOf(a.right, b.right),
                    maxOf(a.bottom, b.bottom),
                )
            }
            place(name, now, all.inflate(it.paddingDp * decor.resources.displayMetrics.density))
        }
        millis = next
        frame++
    }

    private fun second() = frame.toDouble() / screen.fps

    private fun advance(millis: Long) {
        rule.mainClock.advanceTimeBy(millis, ignoreFrameDuration = true)
        ShadowSystemClock.advanceBy(Duration.ofMillis(millis))
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        windows().filter(withInsets::add).forEach(::giveInsets)
    }

    /** Robolectric has no system bars, and an app without their space draws under them. */
    private fun giveInsets(window: View) {
        val density = window.resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).toInt()
        val insets = WindowInsets.Builder()
            .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, px(screen.statusBarDp), 0, 0))
            .setInsets(
                WindowInsets.Type.navigationBars(),
                Insets.of(0, 0, 0, px(screen.navigationBarDp)),
            )
            .build()
        window.setOnApplyWindowInsetsListener { view, _ -> view.onApplyWindowInsets(insets) }
        window.dispatchApplyWindowInsets(insets)
    }

    /** Every window in order: the screen and the sheets and dialogs over it. */
    private fun draw() {
        if (screen.transparent) bitmap.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        windows().forEach { view ->
            val params = view.layoutParams as? WindowManager.LayoutParams
            if (params != null &&
                params.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0
            ) {
                canvas.drawColor((params.dimAmount * 255).toInt() shl 24)
            }
            val at = place(view)
            canvas.save()
            canvas.translate(at.x, at.y)
            view.draw(canvas)
            canvas.restore()
        }
    }

    /** Robolectric leaves every window in the corner; dialogs and menus say where they go. */
    private fun place(window: View): Offset {
        val params = window.layoutParams as? WindowManager.LayoutParams ?: return Offset.Zero
        val screen = android.graphics.Rect(0, 0, decor.width, decor.height)
        val at = android.graphics.Rect()
        Gravity.apply(
            params.gravity,
            window.width,
            window.height,
            screen,
            params.x,
            params.y,
            at,
            window.layoutDirection,
        )
        return Offset(at.left.toFloat(), at.top.toFloat())
    }

    private class Followed(val elements: List<SemanticsMatcher>, val paddingDp: Int)

    private fun SemanticsNode.bounds() =
        boundsInWindow.translate(place((root as ViewRootForTest).view.rootView))

    private fun place(name: String, now: Double, at: Rect) {
        val w = decor.width.toFloat()
        val h = decor.height.toFloat()
        notes.place(name, now, Rect(at.left / w, at.top / h, at.right / w, at.bottom / h))
    }

    private fun nodes(matcher: SemanticsMatcher): List<SemanticsNode> =
        compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes(false)

    internal fun finish() {
        file.finish()
        File(out.parentFile, "${out.nameWithoutExtension}.clip.json").writeText(notes.json())
    }

    override fun close(): Unit = file.close()

    private companion object {
        const val WAIT_SECONDS = 15
        const val REAL_MILLIS = 4L
        const val SCREENS_PER_SECOND = 1.1f

        val scrollsDown = SemanticsMatcher("scrolls down") {
            SemanticsProperties.VerticalScrollAxisRange in it.config &&
                SemanticsActions.ScrollBy in it.config
        }

        val anyTag = SemanticsMatcher.keyIsDefined(SemanticsProperties.TestTag)

        fun tagged(tag: String): SemanticsMatcher {
            val regex = Regex(tag)
            return SemanticsMatcher("tag $tag") {
                it.config.getOrNull(SemanticsProperties.TestTag)?.let(regex::matches) == true
            }
        }

        @Suppress("UNCHECKED_CAST")
        fun windows(): List<View> {
            val type = Class.forName("android.view.WindowManagerGlobal")
            val field = type.getDeclaredField("mViews").apply { isAccessible = true }
            val all = field.get(type.getMethod("getInstance").invoke(null)) as List<View>
            return all.filter { it.visibility == View.VISIBLE }
        }
    }
}
