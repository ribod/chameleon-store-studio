package dev.ribod.storestudio.video.cli.sound

import dev.ribod.storestudio.video.model.Note
import java.util.Random
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/** The drum closest to the General MIDI number [pitch]. */
internal fun drum(pitch: Int, random: Random, v: Double): Sound {
    val sound = when (Note.drumName(pitch)) {
        "kick" -> Sound(kick(random))
        "snare" -> Sound(snare(random))
        "clap" -> Sound(clap(random), clap(random))
        "hat" -> Sound(hat(random, open = false))
        "open-hat" -> Sound(hat(random, open = true))
        "tom" -> Sound(tom(random))
        "crash" -> Sound(crash(random), crash(random))
        else -> Sound(shaker(random))
    }
    sound.left.times(v)
    if (sound.right !== sound.left) sound.right.times(v)
    return sound
}

private fun kick(random: Random): FloatArray {
    val click = random.noise(0.32).highPass(2500.0)
    var turns = 0.0
    var i = 0
    return samples(0.32) { t ->
        turns += (48 + 130 * exp(-t / 0.022) + 60 * exp(-t / 0.006)) / RATE
        val x = sin(2 * PI * turns) * exp(-t / 0.11) + 0.35 * click[i++] * exp(-t / 0.003)
        tanh(1.7 * x) * 0.9
    }
}

private fun snare(random: Random): FloatArray {
    val noise = random.noise(0.24).highPass(1500.0)
    var i = 0
    return samples(0.24) { t ->
        val tone = sin(2 * PI * (185 + 80 * exp(-t / 0.012)) * t) * exp(-t / 0.06) * 0.7
        tanh(1.4 * (tone + noise[i++] * exp(-t / 0.075) * 0.5))
    }
}

/** Three quick hands and then the room. */
private fun clap(random: Random): FloatArray {
    val noise = random.noise(0.28).highPass(900.0).lowPass(5200.0)
    var i = 0
    return samples(0.28) { t ->
        var level = 0.0
        for (hit in doubleArrayOf(0.0, 0.011, 0.023)) {
            if (t >= hit) level += exp(-(t - hit) / 0.006) * 0.7
        }
        if (t >= 0.03) level += exp(-(t - 0.03) / 0.07)
        noise[i++] * level * 0.55
    }
}

private fun hat(random: Random, open: Boolean): FloatArray {
    val seconds = if (open) 0.22 else 0.05
    val noise = random.noise(seconds).highPass(7500.0)
    var i = 0
    return samples(seconds) { noise[i++] * exp(-it / if (open) 0.07 else 0.014) * 0.4 }
}

private fun shaker(random: Random): FloatArray {
    val noise = random.noise(0.09).highPass(4500.0).lowPass(11_000.0)
    var i = 0
    return samples(0.09) {
        val swing = sin(PI * it / 0.09)
        noise[i++] * swing * swing * 0.35
    }
}

private fun crash(random: Random): FloatArray {
    val noise = random.noise(2.4).highPass(3500.0)
    var i = 0
    return samples(2.4) { noise[i++] * exp(-it / 0.7) * 0.4 }.fadeOut(0.1)
}

private fun tom(random: Random): FloatArray {
    var turns = 0.0
    return samples(0.4) { t ->
        turns += (95 + 70 * exp(-t / 0.03)) / RATE
        val tone = sin(2 * PI * turns) * exp(-t / 0.14)
        tanh(1.6 * tone + 0.15 * random.nextGaussian() * exp(-t / 0.01))
    }
}
