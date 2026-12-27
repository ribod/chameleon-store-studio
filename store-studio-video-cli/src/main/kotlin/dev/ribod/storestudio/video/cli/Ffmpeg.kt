package dev.ribod.storestudio.video.cli

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.bytedeco.javacpp.Loader
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit

/** Something the person can fix, shown without a stack trace. */
open class VideoException(message: String) : Exception(message)

/** The file is not the one the change was made for. */
class ConflictException(message: String) : VideoException(message)

/**
 * The ffmpeg programs that come with Chameleon. The first use unpacks them to a cache. With
 * `STORESTUDIO_FFMPEG` the one installed in the computer is used, with `ffprobe` next to it.
 */
object Ffmpeg {
    private val own: String? = System.getenv("STORESTUDIO_FFMPEG")?.ifBlank { null }
    val ffmpeg: String by lazy { own ?: bundled(org.bytedeco.ffmpeg.ffmpeg::class.java) }
    private val ffprobe: String by lazy {
        own?.let { File(it).run { resolveSibling(name.replace("ffmpeg", "ffprobe")).path } }
            ?: bundled(org.bytedeco.ffmpeg.ffprobe::class.java)
    }

    private fun bundled(program: Class<*>): String = try {
        Loader.load(program)
    } catch (e: UnsatisfiedLinkError) {
        throw VideoException(
            "ffmpeg cannot start here: ${e.cause?.message ?: e.message}\nInstall ffmpeg in the " +
                "system and set STORESTUDIO_FFMPEG to its path, for example /usr/bin/ffmpeg",
        )
    }

    data class Info(
        val width: Int,
        val height: Int,
        val duration: Double,
        val hasVideo: Boolean,
        val hasAudio: Boolean,
        val frameRate: String?,
        val hasAlpha: Boolean,
    )

    private val encoders: String by lazy { run(listOf(ffmpeg, "-hide_banner", "-encoders")) }

    /** The encoder of the system, or the one that works everywhere. */
    val videoEncoder: String by lazy {
        val mac = "mac" in System.getProperty("os.name").lowercase()
        when {
            mac && "h264_videotoolbox" in encoders -> "h264_videotoolbox"

            // Only in an ffmpeg that the person installed: its license does not let us ship it
            "libx264" in encoders -> "libx264"

            else -> "libopenh264"
        }
    }

    fun probe(file: File): Info {
        if (!file.isFile) throw VideoException("There is no file $file")
        val text = run(
            listOf(
                ffprobe,
                "-v",
                "error",
                "-show_streams",
                "-show_format",
                "-of",
                "json",
                file.path,
            ),
        )
        val json = Json.parseToJsonElement(text).jsonObject
        val streams = json["streams"]?.jsonArray.orEmpty().map { it.jsonObject }
        fun of(type: String) = streams.firstOrNull {
            it["codec_type"]?.jsonPrimitive?.content ==
                type
        }
        val video = of("video")
        val turned = video?.get("side_data_list")?.jsonArray.orEmpty().any {
            val degrees = it.jsonObject["rotation"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0
            degrees.toInt() % 180 != 0
        }
        val width = video?.get("width")?.jsonPrimitive?.content?.toInt() ?: 0
        val height = video?.get("height")?.jsonPrimitive?.content?.toInt() ?: 0
        val duration = json["format"]?.jsonObject?.get("duration")?.jsonPrimitive?.content
        return Info(
            width = if (turned) height else width,
            height = if (turned) width else height,
            duration = duration?.toDoubleOrNull() ?: 0.0,
            hasVideo = video != null,
            hasAudio = of("audio") != null,
            frameRate = video?.get("r_frame_rate")?.jsonPrimitive?.content,
            hasAlpha = video?.get("pix_fmt")?.jsonPrimitive?.content.orEmpty()
                .let { it.startsWith("yuva") || it in ALPHA },
        )
    }

    private val ALPHA = setOf("argb", "rgba", "abgr", "bgra", "gbrap", "gbrap10le", "gbrap12le")

    /** Whether the filters know if the colours are multiplied by their transparency: ffmpeg 8. */
    val marksAlpha: Boolean by lazy {
        "alpha_mode" in run(listOf(ffmpeg, "-hide_banner", "-h", "filter=setparams"))
    }

    /** Runs to the end and returns what it wrote. */
    fun run(command: List<String>): String {
        val log = File.createTempFile("chameleon", ".log")
        try {
            val (code, out) = runProgram(ProcessBuilder(command).redirectError(log), LIMIT)
            if (code != 0) throw failure(log)
            return out
        } finally {
            log.delete()
        }
    }

    private const val LIMIT = 10 * 60L

    fun failure(log: File) =
        VideoException("ffmpeg failed: " + log.readLines().takeLast(6).joinToString("\n"))
}

/**
 * The exit code and the output of a program that may take up to [seconds]. The
 * output goes through a file: waiting on a pipe would never end if the program hangs.
 */
internal fun runProgram(program: ProcessBuilder, seconds: Long): Pair<Int, String> {
    val said = File.createTempFile("chameleon", ".out")
    var process: Process? = null
    try {
        process = program.redirectOutput(said).start()
        process.outputStream.close()
        if (!process.waitFor(seconds, TimeUnit.SECONDS)) {
            throw VideoException("${File(program.command()[0]).name} took too long")
        }
        return process.exitValue() to said.readText()
    } finally {
        process?.destroyForcibly()
        said.delete()
    }
}

/** Takes the place of [out] in one step: what was there is only lost for something finished. */
internal fun File.replace(out: File) {
    Files.move(toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING)
}
