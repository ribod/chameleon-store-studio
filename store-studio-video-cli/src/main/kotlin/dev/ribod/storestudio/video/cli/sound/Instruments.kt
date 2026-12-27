package dev.ribod.storestudio.video.cli.sound

import dev.ribod.storestudio.video.model.Instrument
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

// The formulas of the melodic instruments. [d] is the length of the note in seconds.

internal fun instrument(kind: Instrument, pitch: Int, d: Double, v: Double, random: Random): Sound {
    val hz = frequency(pitch.toDouble())
    return when (kind) {
        Instrument.PIANO -> Sound(piano(hz, d, v))
        Instrument.MANDOLIN -> Sound(mandolin(pitch.toDouble(), d, random).times(v))
        Instrument.BASS -> Sound(bass(hz, d).times(v))
        Instrument.BRASS -> Sound(brass(hz, d, v).times(v))
        Instrument.STRINGS -> Sound(strings(hz, d).times(v))
        Instrument.PAD -> Sound(pad(hz, d).times(v))
        Instrument.BELL -> Sound(bell(hz, maxOf(d, 0.7), v + 0.2).times(v))
        Instrument.LEAD -> Sound(lead(hz, d).times(v))
        Instrument.DRUMS -> drum(pitch, random, v)
    }
}

private fun piano(hz: Double, d: Double, v: Double): FloatArray {
    val length = maxOf(d, 0.25) + 0.25
    val out = FloatArray(frames(length))
    for (h in 1..14) {
        val partial = hz * h * sqrt(1 + 0.0004 * h * h)
        if (partial > 15_000) break
        val amp = 1 / h.toDouble().pow(1.25 - 0.35 * v)
        out.partial(partial, amp, h.toDouble(), 1.1 + 0.55 * h * (hz / 260).pow(0.4))
    }
    val attack = frames(0.003)
    for (i in 0 until attack) out[i] *= i.toFloat() / attack
    return out.fadeOut(0.2).times(0.4 * v)
}

private fun bass(hz: Double, d: Double): FloatArray {
    val body = FloatArray(frames(d + 0.03))
    body.partial(hz, 0.7, 0.0)
    body.saw(hz, 12, gain = 0.55)
    val edge = body.copyOf().highPass(140.0)
    for (i in body.indices) body[i] += (0.7 * tanh(2.5 * edge[i])).toFloat()
    body.envelope(d, 0.004, 0.12, 0.55, 0.03)
    for (i in body.indices) body[i] = (tanh(1.8 * body[i]) * 0.55).toFloat()
    return body
}

private fun brass(hz: Double, d: Double, v: Double): FloatArray {
    val out = FloatArray(frames(d + 0.06))
    // The harmonics open one after another, like a blown attack
    val blow = samples(d + 0.06) { 14 * v * (1 - exp(-it / 0.035)) }
    for (cents in intArrayOf(-7, 0, 7)) {
        for (h in 1..13) {
            if (hz * h > 13_000) break
            val tuned = hz * 2.0.pow(cents / 1200.0) * h
            sine(out.size, tuned, (h * cents).toDouble()) { i, value ->
                out[i] += (value / h).toFloat() * (blow[i] - h * 0.55f).coerceIn(0f, 1f)
            }
        }
    }
    return out.envelope(d, 0.018, 0.15, 0.75, 0.06).times(0.22)
}

/** Short notes are played with a bouncing bow and long ones are held. */
private fun strings(hz: Double, d: Double): FloatArray {
    val short = d < 0.2
    val out = FloatArray(frames(d + 0.08))
    for (cents in intArrayOf(-9, -2, 6)) out.saw(hz, 18, cents, 1.0 / 3)
    out.envelope(
        d,
        attack = if (short) 0.012 else 0.12,
        decay = if (short) 0.07 else 0.5,
        sustain = if (short) 0.25 else 0.85,
        release = 0.08,
    )
    return out.lowPass(5200.0).times(0.7)
}

private fun pad(hz: Double, d: Double): FloatArray {
    val out = FloatArray(frames(d + 0.4))
    for (cents in intArrayOf(-8, 8)) out.saw(hz, 12, cents, 0.5)
    return out.envelope(d, 0.25, 0.6, 0.8, 0.4).lowPass(2200.0).times(0.35)
}

private fun bell(hz: Double, d: Double, bright: Double): FloatArray {
    val out = FloatArray(frames(d))
    out.partial(hz, 1.0, 0.0, 1 / (0.22 * 1.2))
    out.partial(hz * 2, 0.5 * bright, 0.0, 1 / (0.22 * 0.8))
    out.partial(hz * 3.01, 0.3 * bright, 0.0, 1 / (0.22 * 0.5))
    out.partial(hz * 5.02, 0.15 * bright, 0.0, 1 / (0.22 * 0.25))
    val attack = frames(0.002)
    for (i in 0 until attack) out[i] *= i.toFloat() / attack
    return out.fadeOut(0.05).times(0.45)
}

private fun lead(hz: Double, d: Double): FloatArray {
    var phase = 0.0
    val gains = DoubleArray(9) { 1 / (it + 1.0).pow(1.1) }
    val out = samples(d + 0.08) { t ->
        val vibrato = 1 + 0.004 * sin(2 * PI * 5.6 * t) * (t / 0.2).coerceIn(0.0, 1.0)
        phase += 2 * PI * hz * vibrato / RATE
        // Each harmonic comes from the two before it, so `sin` is called only once
        val twice = 2 * cos(phase)
        var before = 0.0
        var now = sin(phase)
        var sum = 0.0
        for (h in 1..9) {
            if (hz * h >= 20_000) break
            sum += now * gains[h - 1]
            val next = twice * now - before
            before = now
            now = next
        }
        sum
    }
    return out.envelope(d, 0.008, 0.15, 0.7, 0.08).lowPass(6000.0).times(0.3)
}

/** Two plucked strings slightly apart. A long note is played as a tremolo. */
private fun mandolin(pitch: Double, d: Double, random: Random): FloatArray {
    if (d < 0.375) return pluck(pitch, maxOf(d, 0.5), random)
    val out = FloatArray(frames(d + 0.3))
    var k = 0
    while (k * 0.0625 < d - 0.01) {
        val one = pluck(pitch, 0.5, random)
        val from = frames(k * 0.0625)
        val gain = if (k % 2 == 0) 0.7f else 0.525f
        for (i in 0 until minOf(one.size, out.size - from)) out[from + i] += one[i] * gain
        k++
    }
    return out.fadeOut(0.02)
}

private fun pluck(pitch: Double, seconds: Double, random: Random): FloatArray {
    val one = string(pitch, seconds, random)
    val two = string(pitch + 0.06, seconds, random)
    for (i in one.indices) one[i] = (one[i] + two[i]) * 0.45f
    return one
}

/** Karplus-Strong: a burst of noise that goes around a delay as long as one period. */
private fun string(pitch: Double, seconds: Double, random: Random): FloatArray {
    val period = RATE / frequency(pitch) - 0.5
    val n = period.toInt()
    val part = period - n
    val burst = FloatArray(n) { random.nextFloat() * 2 - 1 }.lowPass(13_300.0)
    val pick = maxOf(1, (n * 0.1).toInt())
    val out = FloatArray(frames(seconds))
    fun back(i: Int) = if (i < 0) 0.0 else out[i].toDouble()
    for (i in out.indices) {
        var x = if (i < n) burst[i].toDouble() else 0.0
        if (i - pick in 0 until n) x -= 0.8 * burst[i - pick]
        val loop = (1 - part) * back(i - n) + back(i - n - 1) + part * back(i - n - 2)
        out[i] = (x + 0.994 * 0.5 * loop).toFloat()
    }
    out.fadeOut(0.02)
    val peak = out.maxOf { kotlin.math.abs(it) }
    return out.times(1 / (peak + 1e-9))
}
