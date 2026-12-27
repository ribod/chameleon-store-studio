package dev.ribod.storestudio.video.cli.sound

import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

internal const val RATE = 48_000

/** A rendered sound. Mono ones use the same array on both sides. */
internal class Sound(val left: FloatArray, val right: FloatArray = left)

internal fun frequency(pitch: Double) = 440 * 2.0.pow((pitch - 69) / 12)

internal fun frames(seconds: Double) = (seconds * RATE).toInt()

internal inline fun samples(seconds: Double, at: (t: Double) -> Double): FloatArray {
    val out = FloatArray(frames(seconds))
    for (i in out.indices) out[i] = at(i.toDouble() / RATE).toFloat()
    return out
}

/** A sine of [hz], sample by sample, without calling `sin` for each one. */
internal inline fun sine(count: Int, hz: Double, phase: Double, each: (Int, Double) -> Unit) {
    val w = 2 * PI * hz / RATE
    val twice = 2 * cos(w)
    var before = sin(phase - w)
    var now = sin(phase)
    for (i in 0 until count) {
        each(i, now)
        val next = twice * now - before
        before = now
        now = next
    }
}

/** Adds a sine that starts at [amp] and fades as `exp(-t * decay)`. */
internal fun FloatArray.partial(hz: Double, amp: Double, phase: Double, decay: Double = 0.0) {
    val step = exp(-decay / RATE)
    var level = amp
    sine(size, hz, phase) { i, value ->
        this[i] += (value * level).toFloat()
        level *= step
    }
}

/** A sawtooth made of its harmonics, [cents] away from [hz]. */
internal fun FloatArray.saw(hz: Double, harmonics: Int, cents: Int = 0, gain: Double = 1.0) {
    for (h in 1..minOf(harmonics, (15_000 / hz).toInt())) {
        partial(hz * 2.0.pow(cents / 1200.0) * h, 0.55 * gain / h, h * 0.7)
    }
}

/** Attack, decay to [sustain] and a release of [release] seconds after [length]. */
internal fun FloatArray.envelope(
    length: Double,
    attack: Double,
    decay: Double,
    sustain: Double,
    release: Double,
): FloatArray {
    for (i in indices) {
        val t = i.toDouble() / RATE
        val level = if (t <
            attack
        ) {
            t / attack
        } else {
            sustain + (1 - sustain) * exp(-(t - attack) / decay)
        }
        val left = ((length + release - t) / release).coerceIn(0.0, 1.0)
        this[i] = (this[i] * level * left).toFloat()
    }
    return this
}

/** Fades the last [seconds] so that a cut does not click. */
internal fun FloatArray.fadeOut(seconds: Double): FloatArray {
    val count = minOf(frames(seconds), size)
    for (i in 0 until count) this[size - 1 - i] *= i.toFloat() / count
    return this
}

internal fun FloatArray.times(gain: Double): FloatArray {
    for (i in indices) this[i] = (this[i] * gain).toFloat()
    return this
}

internal fun Random.noise(seconds: Double) = samples(seconds) { nextGaussian() }

/** Second order Butterworth filter. */
private fun FloatArray.biquad(hz: Double, high: Boolean): FloatArray {
    val w = 2 * PI * minOf(hz, RATE * 0.45) / RATE
    val alpha = sin(w) / sqrt(2.0)
    val c = cos(w)
    val a0 = 1 + alpha
    val b0 = (if (high) 1 + c else 1 - c) / 2 / a0
    val b1 = (if (high) -(1 + c) else 1 - c) / a0
    val a1 = -2 * c / a0
    val a2 = (1 - alpha) / a0
    var x1 = 0.0
    var x2 = 0.0
    var y1 = 0.0
    var y2 = 0.0
    for (i in indices) {
        val x = this[i].toDouble()
        val y = b0 * x + b1 * x1 + b0 * x2 - a1 * y1 - a2 * y2
        x2 = x1
        x1 = x
        y2 = y1
        y1 = y
        this[i] = y.toFloat()
    }
    return this
}

internal fun FloatArray.lowPass(hz: Double) = biquad(hz, high = false)

internal fun FloatArray.highPass(hz: Double) = biquad(hz, high = true)
