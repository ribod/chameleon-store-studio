package dev.ribod.storestudio.gradle.tasks

import org.gradle.testfixtures.ProjectBuilder
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.PrintStream

class StoreDoctorTaskTest {

    private fun captureStdout(block: () -> Unit): String {
        val original = System.out
        val buffer = ByteArrayOutputStream()
        System.setOut(PrintStream(buffer))
        try {
            block()
        } finally {
            System.setOut(original)
        }
        return buffer.toString(Charsets.UTF_8)
    }

    @Test
    fun reportsConfiguredToolchainAndCredentials() {
        val project = ProjectBuilder.builder().build()
        project.pluginManager.apply("dev.ribod.storestudio")
        val task = project.tasks.getByName("storeDoctor") as StoreDoctorTask
        task.configuredVariant.set("release")
        task.androidPluginApplied.set(true)
        task.kspPluginApplied.set(true)
        task.hasGooglePlayConfigured.set(true)
        task.hasAppStoreConfigured.set(true)
        task.targets.set(setOf("PLAY_STORE", "APP_STORE"))

        val output = captureStdout { task.checkEnvironment() }
        assertTrue(output.contains("[✓] JDK Runtime:"))
        assertTrue(output.contains("[✓] Android Gradle Plugin: Active"))
        assertTrue(output.contains("[✓] Kotlin Symbol Processing: KSP plugin active"))
        assertTrue(output.contains("[✓] Rendering Variant: 'release'"))
        assertTrue(output.contains("PLAY_STORE"))
        assertTrue(output.contains("APP_STORE"))
        assertTrue(output.contains("[✓] Google Play Credentials: Bound and available"))
        assertTrue(output.contains("[✓] App Store Credentials: Bound and available"))
    }

    @Test
    fun reportsMissingPluginsAndDisabledPublishing() {
        val project = ProjectBuilder.builder().build()
        project.pluginManager.apply("dev.ribod.storestudio")
        val task = project.tasks.getByName("storeDoctor") as StoreDoctorTask
        task.configuredVariant.set("debug")
        task.androidPluginApplied.set(false)
        task.kspPluginApplied.set(false)
        task.hasGooglePlayConfigured.set(false)
        task.hasAppStoreConfigured.set(false)
        task.targets.set(setOf("PLAY_STORE"))

        val output = captureStdout { task.checkEnvironment() }
        assertTrue(output.contains("[!] Android Gradle Plugin: Not detected"))
        assertTrue(output.contains("[!] KSP Plugin: Missing"))
        assertTrue(output.contains("[-] Google Play Credentials: Not configured"))
        assertTrue(output.contains("[-] App Store Credentials: Not configured"))
    }
}
