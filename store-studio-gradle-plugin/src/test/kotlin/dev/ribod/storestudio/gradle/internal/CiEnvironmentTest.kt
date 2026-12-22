package dev.ribod.storestudio.gradle.internal

import org.gradle.api.GradleException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

class CiEnvironmentTest {

    @Test
    fun detectsStandardCiProvidersAndIgnoresFalseyValues() {
        assertFalse(isCiEnvironment { null })
        assertFalse(isCiEnvironment(mapOf("CI" to "")::get))
        assertFalse(isCiEnvironment(mapOf("CI" to "   ")::get))
        assertFalse(isCiEnvironment(mapOf("CI" to "false")::get))
        assertFalse(isCiEnvironment(mapOf("CI" to "FALSE")::get))
        assertFalse(isCiEnvironment(mapOf("CI" to "0")::get))

        assertTrue(isCiEnvironment(mapOf("CI" to "true")::get))
        assertTrue(isCiEnvironment(mapOf("CI" to "1")::get))
        assertTrue(isCiEnvironment(mapOf("GITHUB_ACTIONS" to "true")::get))
        assertTrue(isCiEnvironment(mapOf("GITLAB_CI" to "true")::get))
        assertTrue(isCiEnvironment(mapOf("TF_BUILD" to "True")::get))
        assertTrue(isCiEnvironment(mapOf("JENKINS_URL" to "https://ci.example")::get))
        assertTrue(isCiEnvironment(mapOf("BITRISE_IO" to "true")::get))
        assertTrue(isCiEnvironment(mapOf("CM_BUILD_ID" to "123")::get))
    }

    @Test
    fun parsesValidDurationOptionsAndRejectsInvalidValues() {
        assertEquals(Duration.ofSeconds(180), parseDurationOption("180", "opt"))
        assertEquals(Duration.ofMinutes(3), parseDurationOption("3m", "opt"))
        assertEquals(Duration.ofSeconds(60), parseDurationOption("60s", "opt"))
        assertEquals(Duration.ofMinutes(2), parseDurationOption("PT2M", "opt"))

        assertThrows(GradleException::class.java) { parseDurationOption("0s", "opt") }
        assertThrows(GradleException::class.java) { parseDurationOption("-5s", "opt") }
        assertThrows(GradleException::class.java) { parseDurationOption("abc", "opt") }
    }

    @Test
    fun parsesPositiveIntOptionsAndRejectsInvalidValues() {
        assertEquals(1, parsePositiveIntOption("1", "opt"))
        assertEquals(4, parsePositiveIntOption(" 4 ", "opt"))

        assertThrows(GradleException::class.java) { parsePositiveIntOption("0", "opt") }
        assertThrows(GradleException::class.java) { parsePositiveIntOption("-2", "opt") }
        assertThrows(GradleException::class.java) { parsePositiveIntOption("abc", "opt") }
    }
}
