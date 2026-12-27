package dev.ribod.storestudio.video.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.pow

/** How a value travels from one place to the next. */
@Serializable
public enum class Ease {
    /** Goes a little too far and comes back. */
    @SerialName("spring")
    SPRING,

    @SerialName("smooth")
    SMOOTH,

    /** Fast at first, then it settles. */
    @SerialName("out")
    OUT,

    @SerialName("linear")
    LINEAR,

    @SerialName("cut")
    CUT,
    ;

    /** Progress for [t], both 0 at the beginning and 1 at the end. */
    public fun at(t: Double): Double = when (this) {
        SPRING -> overshoot(t, 0.9)
        SMOOTH -> smoothstep(t)
        OUT -> easeOut(t)
        LINEAR -> t.coerceIn(0.0, 1.0)
        CUT -> if (t >= 0) 1.0 else 0.0
    }
}

public fun smoothstep(t: Double): Double {
    val c = t.coerceIn(0.0, 1.0)
    return c * c * (3 - 2 * c)
}

/** Passes 1 by an amount that grows with [k] and settles on it. */
public fun overshoot(t: Double, k: Double): Double {
    val c = t.coerceIn(0.0, 1.0) - 1
    return 1 + (k + 1) * c.pow(3) + k * c.pow(2)
}

public fun easeOut(t: Double): Double = 1 - (1 - t.coerceIn(0.0, 1.0)).pow(3)
