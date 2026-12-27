package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.ribod.storestudio.video.model.Problem
import dev.ribod.storestudio.video.model.SubtitleTrack
import dev.ribod.storestudio.video.model.parseColor

/** Lines that people can read at once. More than these cover the app. */
private const val LINES = 3

internal fun DrawScope.subtitles(video: VideoPainter, track: SubtitleTrack, t: Double) {
    if (!track.burn) return
    val item = video.timeline.active(track.items, t) ?: return
    val words = video.timeline.resolve(item.text)
    val unit = minOf(size.width, size.height)
    val block = video.measure(track, words, size.width, unit)
    val pad = unit * 0.022f
    val bottom = (track.y * size.height).toFloat()
    val place = Offset((size.width - block.size.width) / 2, bottom - pad - block.size.height)
    track.background?.let {
        // Behind the words only, not as wide as the block may be
        val lines = 0 until block.lineCount
        val left = lines.minOf(block::getLineLeft)
        val right = lines.maxOf(block::getLineRight)
        drawRoundRect(
            color(it),
            Offset(place.x + left - pad, place.y - pad / 2),
            Size(right - left + 2 * pad, block.size.height + pad),
            CornerRadius(pad * 0.7f),
        )
    }
    drawText(block, topLeft = place)
}

private fun VideoPainter.measure(
    track: SubtitleTrack,
    words: String,
    width: Float,
    unit: Float,
): TextLayoutResult {
    val font = (track.font ?: project.font)?.let(timeline::resolve)
    return texts.measure(
        words,
        TextStyle(
            color = color(track.color),
            fontSize = (track.size * unit).sp,
            fontFamily = font?.let { assets.font(it, track.weight) },
            fontWeight = FontWeight(track.weight.coerceIn(1, 1000)),
            lineHeight = 1.25.em,
            textAlign = TextAlign.Center,
        ),
        constraints = Constraints(maxWidth = (track.width * width).toInt().coerceAtLeast(1)),
    )
}

/** Subtitles that take too many lines or that nobody has time to read. */
internal fun VideoPainter.subtitleProblems(): List<Problem> {
    val (width, height) = project.width.toFloat() to project.height.toFloat()
    return project.tracks.filterIsInstance<SubtitleTrack>().flatMap { track ->
        if (parseColor(track.color) == null) return@flatMap emptyList()
        track.items.mapNotNull { item ->
            val words = timeline.resolve(item.text)
            val lines = measure(track, words, width, minOf(width, height)).lineCount
            val speed = words.length / (item.end - item.start)
            when {
                track.burn && lines > LINES ->
                    "in $locale the subtitle takes $lines lines; use shorter pieces"

                speed > MAX_LETTERS -> "in $locale there is no time to read the subtitle"

                else -> null
            }?.let { Problem(false, item.id, it) }
        }
    }
}

/** Letters in a second. Netflix asks for 20 at most for adults. */
private const val MAX_LETTERS = 21
