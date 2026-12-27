package dev.ribod.storestudio.video.engine

import kotlin.math.pow
import kotlin.math.roundToLong

private val NUMBER_REGEX = Regex("\\d+(?:[.,]\\d+)*")

/**
 * Replaces every number in [text] with its value scaled by [progress] in [0, 1], keeping
 * surrounding symbols, decimals, and thousands separators identical.
 */
internal fun countTextNumbers(text: String, progress: Double): String {
    val p = progress.coerceIn(0.0, 1.0)
    if (p >= 0.9999) return text
    return NUMBER_REGEX.replace(text) { match ->
        formatScaledNumber(match.value, p)
    }
}

private fun formatScaledNumber(raw: String, progress: Double): String {
    val lastSep = raw.indexOfLast { it == '.' || it == ',' }
    val sepChar = if (lastSep >= 0) raw[lastSep] else null
    val digitsAfter = if (lastSep >= 0) raw.length - lastSep - 1 else 0
    val sepCount = raw.count { it == '.' || it == ',' }

    // A single separator followed by 3 digits is treated as a thousands separator.
    val hasDecimals = sepChar != null && (sepCount > 1 || digitsAfter != 3) &&
        !(sepCount > 1 && raw.lastIndexOf(sepChar) != lastSep)
    val decimalSep = if (hasDecimals) sepChar else null
    val decimals = if (hasDecimals) digitsAfter else 0
    val thousandsSep = when {
        hasDecimals && sepCount > 1 -> raw.firstOrNull {
            (it == '.' || it == ',') &&
                it != decimalSep
        }

        !hasDecimals && sepChar != null -> sepChar

        else -> null
    }

    val intPart = if (hasDecimals) raw.substring(0, lastSep) else raw
    val fracPart = if (hasDecimals) raw.substring(lastSep + 1) else ""
    val intDigits = intPart.filter(Char::isDigit)
    val fullValue = buildString {
        append(intDigits.ifEmpty { "0" })
        if (hasDecimals) append('.').append(fracPart)
    }.toDoubleOrNull() ?: return raw

    val factor = 10.0.pow(decimals)
    val scaledMinor = (fullValue * progress * factor).roundToLong()
    val pow10 = factor.roundToLong()
    val scaledInt = (scaledMinor / pow10).toString()
    val scaledFrac = if (hasDecimals) {
        (scaledMinor % pow10).toString().padStart(
            decimals,
            '0',
        )
    } else {
        ""
    }

    val groupedInt = if (thousandsSep != null) {
        groupThousands(scaledInt, thousandsSep)
    } else {
        scaledInt
    }
    return if (hasDecimals) "$groupedInt$decimalSep$scaledFrac" else groupedInt
}

private fun groupThousands(digits: String, separator: Char): String {
    if (digits.length <= 3) return digits
    val out = StringBuilder(digits.length + digits.length / 3)
    digits.forEachIndexed { idx, ch ->
        if (idx > 0 && (digits.length - idx) % 3 == 0) out.append(separator)
        out.append(ch)
    }
    return out.toString()
}
