package dev.ribod.storestudio.gradle.internal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Duration

/** Fake renderer: a child JVM running this main from the test classpath. */
object FakeRenderer {
    @JvmStatic
    fun main(args: Array<String>) {
        val results = File(args[1])
        when (args[0]) {
            "env" -> results.writeText(
                listOf(
                    "GITHUB_TOKEN",
                    "ACTIONS_ID_TOKEN_REQUEST_TOKEN",
                    "STORE_STUDIO_TEST_VAR",
                ).mapNotNull(System::getenv).joinToString(),
            )

            "success" -> results.writeText(
                """{"screenshotResults":[{"previewId":"a","imagePath":"a.png",""" +
                    """"error":{"status":"SUCCESS","brokenClasses":[],"missingClasses":[],"problems":[]}}]}""",
            )

            "slow-startup" -> {
                Thread.sleep(700)
                results.writeText(
                    """{"screenshotResults":[{"previewId":"a","imagePath":"a.png",""" +
                        """"error":{"status":"SUCCESS","brokenClasses":[],"missingClasses":[],"problems":[]}}]}""",
                )
            }

            // Like the real renderer: one image at a time, the results only at the end of the batch
            "images-then-results" -> {
                for (id in listOf("a", "b", "c", "d")) {
                    Thread.sleep(400)
                    results.resolveSibling("${id}_0.png").writeText("png")
                }
                results.writeText(
                    listOf("a", "b", "c", "d").joinToString(
                        prefix = """{"screenshotResults":[""",
                        postfix = "]}",
                    ) { """{"previewId":"$it","imagePath":"${it}_0.png"}""" },
                )
            }

            "mid-batch-stall" -> {
                results.resolveSibling("a_0.png").writeText("png")
                Thread.sleep(60_000)
            }

            "hang" -> Thread.sleep(60_000)
        }
    }
}

class RendererProcessTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    private fun start(mode: String, results: File): Process = ProcessBuilder(
        System.getProperty("java.home") + "/bin/java",
        "-cp",
        System.getProperty("java.class.path"),
        FakeRenderer::class.java.name,
        mode,
        results.absolutePath,
    ).also {
        it.environment()["GITHUB_TOKEN"] = "secret"
        it.environment()["ACTIONS_ID_TOKEN_REQUEST_TOKEN"] =
            "secret"
        it.environment()["STORE_STUDIO_TEST_VAR"] = "kept"
    }
        .scrubCredentials()
        .start()

    @Test
    fun childSeesOnlyAllowlistedEnv() {
        val out = tempDir.newFile()
        start("env", out).waitFor()
        assertEquals("kept", out.readText())
    }

    @Test
    fun deliveredResultsEndTheWaitWithoutFailure() {
        val out = tempDir.newFile()
        val process = start("success", out)
        val failure =
            awaitRenderer(
                process,
                out,
                tempDir.root,
                setOf("a"),
                Duration.ofSeconds(30),
                Duration.ofSeconds(30),
                100,
            )
        assertNull(failure)
        assertEquals(1, readLayoutlibResults(out).size)
    }

    @Test
    fun stalledRendererIsKilledAndReported() {
        val out = tempDir.newFile()
        out.delete()
        val process = start("hang", out)
        val failure =
            awaitRenderer(
                process,
                out,
                tempDir.root,
                setOf("a"),
                Duration.ofMillis(500),
                Duration.ofSeconds(30),
                100,
            )
        assertNotNull(failure)
        assertTrue(failure!!.startsWith("timed out during startup"))
        process.waitFor()
        assertFalse(process.isAlive)
    }

    @Test
    fun slowStartupWithinStartupTimeoutSucceedsEvenWhenExceedingStallTimeout() {
        val out = tempDir.newFile()
        out.delete()
        val process = start("slow-startup", out)
        val failure = awaitRenderer(
            process = process,
            resultsFile = out,
            imagesDir = tempDir.root,
            wantedIds = setOf("a"),
            stallTimeout = Duration.ofMillis(300),
            totalTimeout = Duration.ofSeconds(30),
            pollMs = 100,
            startupTimeout = Duration.ofSeconds(10),
        )
        assertNull(failure)
        assertEquals(1, readLayoutlibResults(out).size)
    }

    @Test
    fun hungStartupExceedingStartupTimeoutIsKilledAndReported() {
        val out = tempDir.newFile()
        out.delete()
        val process = start("hang", out)
        val failure = awaitRenderer(
            process = process,
            resultsFile = out,
            imagesDir = tempDir.root,
            wantedIds = setOf("a"),
            stallTimeout = Duration.ofSeconds(10),
            totalTimeout = Duration.ofSeconds(30),
            pollMs = 100,
            startupTimeout = Duration.ofMillis(500),
        )
        assertNotNull(failure)
        assertTrue(
            "Expected startup timeout message, got: $failure",
            failure!!.startsWith("timed out during startup"),
        )
        process.waitFor()
        assertFalse(process.isAlive)
    }

    @Test
    fun batchLongerThanStartupTimeoutSucceedsWhileImagesKeepLanding() {
        val out = File(tempDir.root, "results.json")
        val failure = awaitRenderer(
            process = start("images-then-results", out),
            resultsFile = out,
            imagesDir = tempDir.root,
            wantedIds = setOf("a", "b", "c", "d"),
            stallTimeout = Duration.ofMillis(1300),
            totalTimeout = Duration.ofSeconds(30),
            pollMs = 100,
            startupTimeout = Duration.ofMillis(1300),
        )
        assertNull(failure)
        assertEquals(4, readLayoutlibResults(out).size)
    }

    @Test
    fun stallAfterFirstResultUsesStallTimeoutInsteadOfStartupTimeout() {
        val out = tempDir.newFile()
        out.delete()
        val process = start("mid-batch-stall", out)
        val failure = awaitRenderer(
            process = process,
            resultsFile = out,
            imagesDir = tempDir.root,
            wantedIds = setOf("a", "b"),
            stallTimeout = Duration.ofMillis(400),
            totalTimeout = Duration.ofSeconds(30),
            pollMs = 100,
            startupTimeout = Duration.ofSeconds(10),
        )
        assertNotNull(failure)
        assertTrue(
            "Expected stall message, got: $failure",
            failure!!.startsWith("stalled"),
        )
        process.waitFor()
        assertFalse(process.isAlive)
    }
}
