package dev.ribod.storestudio.video.cli.sound

import kotlin.math.abs
import kotlin.math.max

/** Highest sample the limiter lets through: -1 dBFS. */
private const val CEILING = 0.89f

/** A small room, as Freeverb makes it: eight echoes with feedback and four that blur them. */
internal fun reverb(input: FloatArray, spread: Int): FloatArray {
    val out = FloatArray(input.size)
    for (length in intArrayOf(1215, 1293, 1390, 1476, 1548, 1623, 1695, 1760)) {
        val line = FloatArray(length + spread)
        var at = 0
        var damped = 0f
        for (i in input.indices) {
            val echo = line[at]
            out[i] += echo
            damped = echo * 0.7f + damped * 0.3f
            line[at] = input[i] * 0.015f + damped * 0.82f
            at = (at + 1) % line.size
        }
    }
    for (length in intArrayOf(605, 480, 371, 245)) {
        val line = FloatArray(length + spread)
        var at = 0
        for (i in out.indices) {
            val old = line[at]
            line[at] = out[i] + old * 0.5f
            out[i] = old - out[i]
            at = (at + 1) % line.size
        }
    }
    return out
}

/**
 * Lowers the volume around the peaks, smoothly and before they come, so that no sample of either
 * side goes over [CEILING].
 */
internal fun limit(left: FloatArray, right: FloatArray, window: Int = 240) {
    val need = FloatArray(left.size) {
        val peak = max(abs(left[it]), abs(right[it]))
        if (peak > CEILING) CEILING / peak else 1f
    }
    // The lowest gain nearby, and then its average: it never ends above what a sample needs
    val lowest = FloatArray(need.size)
    val queue = IntArray(need.size)
    var head = 0
    var tail = 0
    var next = 0
    for (i in need.indices) {
        while (next < need.size && next <= i + window) {
            while (tail > head && need[queue[tail - 1]] >= need[next]) tail--
            queue[tail++] = next++
        }
        while (queue[head] < i - window) head++
        lowest[i] = need[queue[head]]
    }
    var sum = 0.0
    var from = 0
    var to = 0
    for (i in need.indices) {
        while (to < need.size && to <= i + window) sum += lowest[to++]
        while (from < i - window) sum -= lowest[from++]
        val gain = (sum / (to - from)).toFloat()
        left[i] = (left[i] * gain).coerceIn(-CEILING, CEILING)
        right[i] = (right[i] * gain).coerceIn(-CEILING, CEILING)
    }
}
