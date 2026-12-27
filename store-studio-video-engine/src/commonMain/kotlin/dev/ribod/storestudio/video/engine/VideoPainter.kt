package dev.ribod.storestudio.video.engine

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.ribod.storestudio.video.model.AudioTrack
import dev.ribod.storestudio.video.model.ClipTime
import dev.ribod.storestudio.video.model.DeviceTrack
import dev.ribod.storestudio.video.model.EffectTrack
import dev.ribod.storestudio.video.model.LiftTrack
import dev.ribod.storestudio.video.model.MediaTrack
import dev.ribod.storestudio.video.model.NotesTrack
import dev.ribod.storestudio.video.model.ShapeTrack
import dev.ribod.storestudio.video.model.SubtitleTrack
import dev.ribod.storestudio.video.model.TapTrack
import dev.ribod.storestudio.video.model.TextTrack
import dev.ribod.storestudio.video.model.Timeline
import dev.ribod.storestudio.video.model.VideoProject
import org.jetbrains.skia.RuntimeEffect

/**
 * Draws one instant of a video. The result depends only on the project, the assets and the time,
 * so the browser preview and the exported file show the same picture.
 */
public class VideoPainter(
    public val project: VideoProject,
    public val locale: String,
    internal val assets: VideoAssets,
    private val fonts: FontFamily.Resolver,
) {
    private var depth = 0
    private val inner = HashMap<String, VideoPainter>()
    private val paths = HashMap<String, Path?>()

    /** Draws the video that [path] names. A video inside itself stops after a few turns. */
    internal fun video(path: String): VideoPainter? = inner[path] ?: run {
        val project = assets.video(path)?.takeIf { depth < MAX_DEPTH } ?: return null
        VideoPainter(project, locale, assets, fonts).also {
            it.depth = depth + 1
            inner[path] = it
        }
    }

    private val effects = HashMap<String, RuntimeEffect?>()

    internal fun effect(code: String): RuntimeEffect? =
        effects.getOrPut(code) { compileShader(code).getOrNull() }

    /** Null when the text is not a path. */
    internal fun path(data: String): Path? = paths.getOrPut(data) {
        runCatching { PathParser().parsePathString(data).toPath() }.getOrNull()
            ?.takeUnless { it.isEmpty }
    }

    internal val timeline: Timeline = Timeline(project, locale)
    internal val texts: TextMeasurer =
        TextMeasurer(fonts, Density(1f), LayoutDirection.Ltr, cacheSize = 256)

    internal val shadows: Shadows = Shadows()

    /** The files and seconds of the clips on screen, so a preview can load them before time. */
    public fun clipsAt(seconds: Double): List<Pair<String, Double>> =
        project.tracks.flatMap { track ->
            when (track) {
                is DeviceTrack -> listOfNotNull(timeline.active(track.items, seconds)).mapNotNull {
                    source(it.clip, it.from, it.start, it.speed, seconds)
                }

                is MediaTrack -> track.items.filter {
                    seconds >= it.start && seconds < it.end
                }.mapNotNull {
                    it.clip?.let { clip -> source(clip, it.from, it.start, it.speed, seconds) }
                }

                else -> emptyList()
            }
        }.flatMap { (path, second) -> video(path)?.clipsAt(second) ?: listOf(path to second) }

    /**
     * How wide each clip is seen at most on a canvas of [size], so a preview does not load more
     * detail than is shown, nor less. [aspect] is how many times higher than wide a clip is; those
     * it does not know are left out.
     */
    public fun clipWidths(size: Size, aspect: (String) -> Float?): Map<String, Float> {
        val widths = HashMap<String, Float>()
        fun seen(clip: String, width: (Float) -> Float) {
            val path = project.clips[clip]?.src?.let(timeline::resolve) ?: return
            val inside = video(path)
            if (inside != null) {
                inside.clipWidths(size, aspect).forEach { (inner, wide) ->
                    widths[inner] = maxOf(wide, widths[inner] ?: 0f)
                }
            } else {
                aspect(path)?.let { widths[path] = maxOf(width(it), widths[path] ?: 0f) }
            }
        }
        project.tracks.forEach { track ->
            when (track) {
                is DeviceTrack -> track.items.forEach { item ->
                    seen(item.clip) { widest(track, item, size, it) }
                }

                is MediaTrack -> track.items.forEach { item ->
                    seen(item.clip ?: return@forEach) {
                        val wide = size.width * (item.box?.width ?: 1.0).toFloat()
                        val high = size.height * (item.box?.height ?: 1.0).toFloat()
                        maxOf(wide, high / it) * (1 + item.drift.toFloat())
                    }
                }

                else -> Unit
            }
        }
        return widths
    }

    internal fun source(
        clip: String,
        from: ClipTime,
        start: Double,
        speed: Double,
        seconds: Double,
    ): Pair<String, Double>? {
        val src = project.clips[clip]?.src?.let(timeline::resolve) ?: return null
        return src to timeline.clipSecond(clip, from, start, speed, seconds)
    }

    /** Tracks paint in order, scaled to fill the width of the canvas. */
    public fun DrawScope.paint(seconds: Double) {
        clipRect {
            project.tracks.forEach { track ->
                when (track) {
                    is MediaTrack -> media(this@VideoPainter, track, seconds)
                    is DeviceTrack -> phone(this@VideoPainter, track, seconds)
                    is LiftTrack -> lifts(this@VideoPainter, track, seconds)
                    is TapTrack -> taps(this@VideoPainter, track, seconds)
                    is TextTrack -> texts(this@VideoPainter, track, seconds)
                    is ShapeTrack -> shapes(this@VideoPainter, track, seconds)
                    is EffectTrack -> effects(this@VideoPainter, track, seconds)
                    is SubtitleTrack -> subtitles(this@VideoPainter, track, seconds)
                    is AudioTrack, is NotesTrack -> Unit
                }
            }
        }
    }

    private companion object {
        const val MAX_DEPTH = 4
    }
}

/** The frame at [seconds], read while drawing so that a new time does not recompose. */
@Composable
public fun VideoFrame(painter: VideoPainter, seconds: () -> Double, modifier: Modifier = Modifier) {
    val current = remember(painter) { painter }
    Canvas(modifier) { with(current) { paint(seconds()) } }
}
