package dev.ribod.storestudio.gradle.internal

import org.gradle.api.GradleException
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import java.time.Duration

/**
 * Environment variables indicating execution inside a CI/CD runner.
 * Includes `CI` plus provider-specific variables for platforms that may omit `CI`.
 */
internal val CI_INDICATOR_ENV_VARS: List<String> = listOf(
    "CI",
    "GITHUB_ACTIONS",
    "GITLAB_CI",
    "TF_BUILD",
    "JENKINS_URL",
    "TEAMCITY_VERSION",
    "BITRISE_IO",
    "CIRCLECI",
    "BUILDKITE",
    "CM_BUILD_ID",
    "CODEBUILD_BUILD_ID",
)

internal fun isTruthyEnvValue(value: String?): Boolean {
    val normalized = value?.trim()?.lowercase().orEmpty()
    return normalized.isNotEmpty() && normalized != "false" && normalized != "0"
}

internal fun isCiEnvironment(envLookup: (String) -> String?): Boolean =
    CI_INDICATOR_ENV_VARS.any { isTruthyEnvValue(envLookup(it)) }

/** Configuration-cache-safe CI detection backed by Gradle's [ProviderFactory]. */
internal fun isCiEnvironment(providers: ProviderFactory): Provider<Boolean> = CI_INDICATOR_ENV_VARS
    .map { name -> providers.environmentVariable(name).map(::isTruthyEnvValue).orElse(false) }
    .reduce { acc, next -> acc.zip(next) { a, b -> a || b } }

/**
 * Parses a positive duration from plain seconds (`"180"`), `<n>m`/`<n>s` (`"3m"`, `"60s"`),
 * or ISO-8601 (`"PT3M"`).
 */
internal fun parseDurationOption(value: String, optionName: String): Duration {
    val trimmed = value.trim()
    val parsed = trimmed.toLongOrNull()?.let { Duration.ofSeconds(it) }
        ?: Regex("(\\d+)([ms])", RegexOption.IGNORE_CASE).matchEntire(trimmed)?.let {
            val n = it.groupValues[1].toLong()
            if (it.groupValues[2].equals("m", ignoreCase = true)) {
                Duration.ofMinutes(n)
            } else {
                Duration.ofSeconds(n)
            }
        }
        ?: runCatching { Duration.parse(trimmed) }.getOrNull()
    if (parsed == null || parsed.isZero || parsed.isNegative) {
        throw GradleException(
            "Store Studio: Invalid $optionName '$value'. Use e.g. 2m, 120s, or PT2M.",
        )
    }
    return parsed
}

/** Parses a strictly positive integer (`>= 1`). */
internal fun parsePositiveIntOption(value: String, optionName: String): Int {
    val parsed = value.trim().toIntOrNull()
    if (parsed == null || parsed < 1) {
        throw GradleException(
            "Store Studio: Invalid $optionName '$value'. Expected a positive integer (>= 1).",
        )
    }
    return parsed
}
