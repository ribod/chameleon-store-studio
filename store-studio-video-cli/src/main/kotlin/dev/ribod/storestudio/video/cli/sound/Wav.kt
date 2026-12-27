package dev.ribod.storestudio.video.cli.sound

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.math.roundToInt

/** Writes a stereo 16 bit WAV. The file appears whole or not at all. */
internal fun writeWav(file: File, left: FloatArray, right: FloatArray) {
    val data = left.size * 4
    val bytes = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
    bytes.put("RIFF".toByteArray()).putInt(36 + data).put("WAVEfmt ".toByteArray())
    bytes.putInt(16).putShort(1).putShort(2).putInt(RATE).putInt(RATE * 4)
    bytes.putShort(4).putShort(16).put("data".toByteArray()).putInt(data)
    for (i in left.indices) {
        bytes.putShort((left[i].coerceIn(-1f, 1f) * 32767).roundToInt().toShort())
        bytes.putShort((right[i].coerceIn(-1f, 1f) * 32767).roundToInt().toShort())
    }
    val temporary = File.createTempFile("notes", ".tmp", file.absoluteFile.parentFile)
    temporary.writeBytes(bytes.array())
    Files.move(
        temporary.toPath(),
        file.toPath(),
        StandardCopyOption.REPLACE_EXISTING,
        StandardCopyOption.ATOMIC_MOVE,
    )
}
