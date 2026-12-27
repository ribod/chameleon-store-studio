package dev.ribod.storestudio.video.engine

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.ribod.storestudio.video.model.Problem
import dev.ribod.storestudio.video.model.TextAlign
import dev.ribod.storestudio.video.model.TextEnter
import dev.ribod.storestudio.video.model.TextExit
import dev.ribod.storestudio.video.model.TextItem
import dev.ribod.storestudio.video.model.TextTrack
import dev.ribod.storestudio.video.model.overshoot
import dev.ribod.storestudio.video.model.smoothstep

private const val LINE_HEIGHT = 1.136f
private const val WORD_GAP = 0.24f

internal fun DrawScope.texts(video: VideoPainter, track: TextTrack, t: Double) =
    track.items.filter { t >= it.start - 1e-6 && t < it.end - 1e-6 }
        .forEach { text(video, it, t) }

private fun VideoPainter.textStyle(item: TextItem, canvasWidth: Float): TextStyle {
    val size = (item.size * canvasWidth).toFloat()
    val font = (item.font ?: project.font)?.let(timeline::resolve)
    return TextStyle(
        color = color(item.color),
        fontSize = size.sp,
        fontFamily = font?.let { assets.font(it, item.weight) },
        fontWeight = FontWeight(item.weight.coerceIn(1, 1000)),
        letterSpacing = (-0.022).em,
        shadow = Shadow(Color(0x730A1230), Offset(0f, 0.057f * size), 0.295f * size)
            .takeIf { item.shadow && item.outline == null },
        drawStyle = item.outline?.let {
            Stroke(width = (it * size).toFloat().coerceAtLeast(1f), join = StrokeJoin.Round)
        },
    )
}

private fun VideoPainter.wrappedWords(
    item: TextItem,
    rawText: String,
    canvasWidth: Float,
    style: TextStyle,
): List<List<TextLayoutResult>> {
    val size = (item.size * canvasWidth).toFloat()
    val maxLinePx = item.width?.let { (it * canvasWidth).toFloat() }
    return rawText.split('\n').flatMap { paragraph ->
        val measured = paragraph.split(' ').filter(String::isNotEmpty).map {
            texts.measure(it, style, softWrap = false)
        }
        if (maxLinePx == null || measured.size <= 1) {
            listOf(measured)
        } else {
            val out = mutableListOf<List<TextLayoutResult>>()
            var current = mutableListOf<TextLayoutResult>()
            var currentW = 0f
            for (word in measured) {
                val addW = if (current.isEmpty()) {
                    word.size.width.toFloat()
                } else {
                    WORD_GAP * size + word.size.width
                }
                if (current.isNotEmpty() && currentW + addW > maxLinePx) {
                    out.add(current)
                    current = mutableListOf(word)
                    currentW = word.size.width.toFloat()
                } else {
                    current.add(word)
                    currentW += addW
                }
            }
            if (current.isNotEmpty()) out.add(current)
            out
        }
    }
}

private fun lineWidth(line: List<TextLayoutResult>, size: Float) =
    line.sumOf { it.size.width.toDouble() }.toFloat() +
        WORD_GAP * size * (line.size - 1).coerceAtLeast(0)

private fun TextItem.left(line: Float, canvas: Float): Float {
    val at = (x * canvas).toFloat()
    return if (align == TextAlign.LEFT) at else at - line / 2
}

/**
 * Each word of [lines] with where it begins, the middle of its line and the room it has. The room
 * is the one of the same word in [slots], so nothing moves while a number counts.
 */
private inline fun TextItem.eachWord(
    lines: List<List<TextLayoutResult>>,
    slots: List<List<TextLayoutResult>>,
    canvas: Size,
    draw: (word: TextLayoutResult, x: Float, middle: Float, room: Float) -> Unit,
) {
    val size = (this.size * canvas.width).toFloat()
    val top = (y * canvas.height).toFloat() - slots.size * LINE_HEIGHT * size / 2
    lines.forEachIndexed { row, line ->
        val slotLine = slots.getOrNull(row) ?: line
        var x = left(lineWidth(slotLine, size), canvas.width)
        line.forEachIndexed { i, word ->
            val room = (slotLine.getOrNull(i) ?: word).size.width.toFloat()
            draw(word, x, top + (row + 0.5f) * LINE_HEIGHT * size, room)
            x += room + WORD_GAP * size
        }
    }
}

/** Colours from the left to the right of a whole block of text. */
private class Gradient(
    private val colors: List<Color>,
    private val left: Float,
    private val width: Float,
) {
    /** For a word that rests at [x]: a text is painted counting from its own corner. */
    fun at(x: Float): Brush =
        Brush.linearGradient(colors, Offset(left - x, 0f), Offset(left - x + width, 0f))
}

private fun DrawScope.write(word: TextLayoutResult, x: Float, place: Offset, gradient: Gradient?) =
    if (gradient == null) {
        drawText(word, topLeft = place)
    } else {
        drawText(word, brush = gradient.at(x), topLeft = place)
    }

private fun DrawScope.text(video: VideoPainter, item: TextItem, t: Double) {
    val canvasW = this.size.width
    val size = (item.size * canvasW).toFloat()
    val resolved = video.timeline.resolve(item.text)
    val style = video.textStyle(item, canvasW)
    val styledFinal = video.wrappedWords(item, resolved, canvasW, style)
    val widest = styledFinal.maxOfOrNull { lineWidth(it, size) } ?: 0f
    val gradient = item.colors?.takeIf { it.size >= 2 }?.let { hex ->
        Gradient(hex.map(::color), item.left(widest, canvasW), widest.coerceAtLeast(1f))
    }
    val leave = if (item.exit == TextExit.FADE) smoothstep((t - (item.end - 0.16)) / 0.16) else 0.0
    val top = (item.y * this.size.height).toFloat() - styledFinal.size * LINE_HEIGHT * size / 2
    val countP = item.count?.takeIf { it > 0.0 }?.let { smoothstep((t - item.start) / it) }
    val displayLines = if (countP != null && countP < 0.9999) {
        video.wrappedWords(item, countTextNumbers(resolved, countP), canvasW, style)
    } else {
        styledFinal
    }

    // Draw rounded highlight band per line sweeping left to right during entry.
    item.highlight?.let { hl ->
        val bandColor = color(hl)
        val bandP = if (item.enter == TextEnter.CUT) 1.0 else smoothstep((t - item.start) / 0.38)
        val padX = size * 0.22f
        val padY = size * 0.08f
        val r = CornerRadius(size * 0.18f)
        faded(1.0 - leave) {
            styledFinal.forEachIndexed { row, line ->
                val lw = lineWidth(line, size)
                val lx = item.left(lw, canvasW) - padX
                val ly = top + row * LINE_HEIGHT * size + (LINE_HEIGHT * size - size) * 0.35f - padY
                val bandW = (lw + padX * 2f) * bandP.toFloat()
                if (bandW > 1f) {
                    drawRoundRect(
                        color = bandColor,
                        topLeft = Offset(lx, ly),
                        size = Size(bandW, size + padY * 2f),
                        cornerRadius = r,
                    )
                }
            }
        }
    }

    if (item.enter == TextEnter.TYPE) {
        drawTyped(video, item, displayLines, styledFinal, style, gradient, top, size, t, leave)
        return
    }
    if (item.enter == TextEnter.LETTERS) {
        drawLetters(video, item, displayLines, styledFinal, style, gradient, size, t, leave)
        return
    }
    if (item.enter == TextEnter.ZOOM) {
        val elapsed = t - item.start
        val zoomP = smoothstep(elapsed / 0.38).toFloat()
        val shown = (elapsed / 0.16).coerceIn(0.0, 1.0)
        val sc = 1.38f - 0.38f * zoomP
        val dy = -leave.toFloat() * 0.52f * size
        val blockCenter =
            Offset((item.x * canvasW).toFloat(), (item.y * this.size.height).toFloat())
        faded(shown * (1.0 - leave)) {
            withTransform({
                translate(0f, dy)
                scale(sc, sc, blockCenter)
            }) {
                item.eachWord(displayLines, styledFinal, this.size) { word, x, middle, room ->
                    val drawX = x + (room - word.size.width) * 0.5f
                    write(word, x, Offset(drawX, middle - word.size.height / 2f), gradient)
                }
            }
        }
        return
    }

    var order = 0
    item.eachWord(displayLines, styledFinal, this.size) { word, x, middle, room ->
        val turn = if (item.enter == TextEnter.WORD_RISE) order else 0
        val elapsed = t - item.start - turn * 0.065
        val moves = item.enter == TextEnter.WORD_RISE || item.enter == TextEnter.RISE
        val rise = if (moves) overshoot(elapsed / 0.38, 1.5).toFloat() else 1f
        val slides = item.enter == TextEnter.SLIDE
        val slideP = if (slides) overshoot(elapsed / 0.38, 1.2).toFloat() else 1f
        val cut = item.enter == TextEnter.CUT
        val shown = if (cut) 1.0 else (elapsed / 0.16).coerceIn(0.0, 1.0)
        val dy = (1 - rise) * 0.8f * size - leave.toFloat() * 0.52f * size
        val dx = (slideP - 1f) * 0.85f * size
        val sc = 0.8f + 0.2f * rise
        val drawX = x + (room - word.size.width) * 0.5f + dx
        faded(shown * (1 - leave)) {
            withTransform({
                translate(drawX + word.size.width / 2f, middle + dy)
                scale(sc, sc, Offset.Zero)
            }) {
                val corner = Offset(-word.size.width / 2f, -word.size.height / 2f)
                write(word, x, corner, gradient)
            }
        }
        order++
    }
}

private fun DrawScope.drawTyped(
    video: VideoPainter,
    item: TextItem,
    lines: List<List<TextLayoutResult>>,
    slotLines: List<List<TextLayoutResult>>,
    style: TextStyle,
    gradient: Gradient?,
    top: Float,
    size: Float,
    t: Double,
    leave: Double,
) {
    val canvasW = this.size.width
    val totalChars = lines.sumOf { line ->
        line.sumOf { it.layoutInput.text.text.letters().size }
    }.coerceAtLeast(1)
    val typeDur = ((item.end - item.start) * 0.6).coerceIn(0.35, 0.95)
    val visibleChars = (((t - item.start) / typeDur).coerceIn(0.0, 1.0) * totalChars).toInt()
    val typing = visibleChars < totalChars
    var remaining = visibleChars
    var cursorPos: Offset? = null
    item.eachWord(lines, slotLines, this.size) { word, x, middle, _ ->
        val full = word.layoutInput.text.text.letters()
        val take = remaining.coerceIn(0, full.size)
        if (take > 0) {
            val partial = if (take == full.size) {
                word
            } else {
                video.texts.measure(
                    full.take(take).joinToString(""),
                    style,
                    softWrap = false,
                )
            }
            faded(1.0 - leave) {
                write(partial, x, Offset(x, middle - partial.size.height / 2f), gradient)
            }
            if (typing && remaining <= full.size) {
                cursorPos = Offset(x + partial.size.width + size * 0.06f, middle - size * 0.45f)
            }
        }
        remaining -= full.size
    }
    if (typing) {
        val pos = cursorPos ?: Offset(item.left(lineWidth(slotLines.first(), size), canvasW), top)
        faded(1.0 - leave) {
            drawRect(color(item.color), pos, Size((size * 0.065f).coerceAtLeast(2f), size * 0.9f))
        }
    }
}

private fun DrawScope.drawLetters(
    video: VideoPainter,
    item: TextItem,
    lines: List<List<TextLayoutResult>>,
    slotLines: List<List<TextLayoutResult>>,
    style: TextStyle,
    gradient: Gradient?,
    size: Float,
    t: Double,
    leave: Double,
) {
    var index = 0
    item.eachWord(lines, slotLines, this.size) { word, x, middle, _ ->
        val full = word.layoutInput.text.text
        var at = 0
        for (letter in full.letters()) {
            // Where the whole word has it, so nothing moves when the word is complete
            val cx = x + word.getHorizontalPosition(at, usePrimaryDirection = true)
            at += letter.length
            val glyph = video.texts.measure(letter, style, softWrap = false)
            val elapsed = t - item.start - index * 0.024
            val p = overshoot(elapsed / 0.28, 1.3).toFloat()
            val shown = (elapsed / 0.12).coerceIn(0.0, 1.0)
            val dy = (p - 1f) * -0.55f * size - leave.toFloat() * 0.52f * size
            faded(shown * (1.0 - leave)) {
                write(glyph, cx, Offset(cx, middle - glyph.size.height / 2f + dy), gradient)
            }
            index++
        }
    }
}

/** What only shows when drawing: texts wider than the canvas and paths that cannot be read. */
public fun VideoPainter.textProblems(): List<Problem> {
    val width = project.width.toFloat()
    val broken = brokenPaths().map { Problem(true, it, "the path cannot be read") }
    return broken + shaderProblems() + subtitleProblems() +
        project.tracks.filterIsInstance<TextTrack>().flatMap { it.items }.mapNotNull { item ->
            val box = box(item, width)
            val percent = (box.width * 100).toInt()
            when {
                percent > 94 -> Problem(
                    false,
                    item.id,
                    "in $locale the text takes $percent% of the width; use less text or size",
                )

                box.left < 0 || box.right > 1 -> Problem(
                    false,
                    item.id,
                    "in $locale the text goes out of the video",
                )

                else -> null
            }
        }
}

/** Where each text rests, by its id, as fractions of the canvas. */
public fun VideoPainter.textBoxes(): Map<String, Rect> =
    project.tracks.filterIsInstance<TextTrack>().flatMap { it.items }
        .associate { it.id to box(it, project.width.toFloat()) }

private fun VideoPainter.box(item: TextItem, width: Float): Rect {
    val size = (item.size * width).toFloat()
    val style = textStyle(item, width)
    val lines = wrappedWords(item, timeline.resolve(item.text), width, style)
    val widest = lines.maxOfOrNull { lineWidth(it, size) } ?: 0f
    val left = item.left(widest, width) / width
    val half = lines.size * LINE_HEIGHT * size / 2 / project.height
    return Rect(left, item.y.toFloat() - half, left + widest / width, item.y.toFloat() + half)
}

/**
 * What a person counts as letters: an emoji or an accent of several characters is one.
 * shortcut: scripts that join their letters, like Arabic, should enter by words.
 */
internal fun String.letters(): List<String> = buildList<String> {
    for (c in this@letters) {
        val last = lastOrNull()
        val joins = last != null &&
            (
                c.isLowSurrogate() || c in '\u0300'..'\u036F' || c == '\uFE0F' || c == '\u200D' ||
                    c == '\u20E3' || last.endsWith('\u200D')
                )
        if (joins) set(lastIndex, last + c) else add("$c")
    }
}.fold(emptyList()) { all, letter ->
    // Skin tones, and the two halves of a flag
    val last = all.lastOrNull()
    val tone = letter.length == 2 && letter[0] == '\uD83C' && letter[1] in '\uDFFB'..'\uDFFF'
    val flag = letter.isFlagHalf() && last != null && last.isFlagHalf()
    if (last != null && (tone || flag)) all.dropLast(1) + (last + letter) else all + letter
}

private fun String.isFlagHalf() =
    length == 2 && this[0] == '\uD83C' && this[1] in '\uDDE6'..'\uDDFF'
