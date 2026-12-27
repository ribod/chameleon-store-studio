package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.model.SubtitleTrack
import dev.ribod.storestudio.video.model.Timeline
import dev.ribod.storestudio.video.model.VideoProject
import java.util.Locale
import kotlin.math.roundToLong

/** Reads and writes `.srt` and `.vtt`, the files that YouTube and other editors take. */
internal object SubtitleFile {
    class Line(val start: Double, val end: Double, val text: String)

    private val TIME = Regex("""(?:(\d+):)?(\d{1,2}):(\d{2})[.,](\d{1,3})""")
    private val TAG = Regex("<[^>]*>|\\{\\\\[^}]*\\}")

    fun read(text: String): List<Line> =
        text.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
            .split(Regex("\n[ \t]*\n")).mapNotNull { block ->
                val lines = block.trim('\n').lines()
                val at = lines.indexOfFirst { "-->" in it }
                if (at < 0) return@mapNotNull null
                val (start, end) = lines[at].split("-->").map(::seconds)
                val words = lines.drop(at + 1).joinToString("\n") { it.replace(TAG, "").trim() }
                Line(start, end, words.trim()).takeIf { it.text.isNotEmpty() }
            }.ifEmpty { throw VideoException("The file has no subtitles") }

    private fun seconds(text: String): Double {
        val (hours, minutes, seconds, rest) = TIME.find(text)?.destructured
            ?: throw VideoException("\"${text.trim()}\" is not a time like 00:00:02,500")
        return (hours.toIntOrNull() ?: 0) * 3600 + minutes.toInt() * 60 + seconds.toInt() +
            rest.padEnd(3, '0').toInt() / 1000.0
    }

    /** What is read in [locale], or null when the video has no subtitles. */
    fun lines(project: VideoProject, locale: String): List<Line>? {
        val timeline = Timeline(project, locale)
        return project.tracks.filterIsInstance<SubtitleTrack>().ifEmpty { return null }
            .flatMap { it.items }.sortedBy { it.start }
            .map { Line(it.start, it.end, timeline.resolve(it.text)) }
    }

    fun srt(lines: List<Line>): String = lines.withIndex().joinToString("\n") { (i, it) ->
        "${i + 1}\n${time(it.start, ',')} --> ${time(it.end, ',')}\n${it.text}\n"
    }

    fun vtt(lines: List<Line>): String = "WEBVTT\n\n" + lines.joinToString("\n") {
        "${time(it.start, '.')} --> ${time(it.end, '.')}\n${it.text}\n"
    }

    private fun time(seconds: Double, point: Char): String {
        val all = (seconds * 1000).roundToLong()
        val (s, ms) = all / 1000 to all % 1000
        return String.format(
            Locale.ROOT,
            "%02d:%02d:%02d%c%03d",
            s / 3600,
            s / 60 % 60,
            s % 60,
            point,
            ms,
        )
    }
}
