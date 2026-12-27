package dev.ribod.storestudio.videos

import android.app.Application
import android.content.ComponentName
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.Description
import org.junit.runner.JUnitCore
import org.junit.runner.RunWith
import org.junit.runner.notification.RunListener
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale
import kotlin.system.exitProcess

/**
 * Records every clip that [ClipSettings] finds. Robolectric is what draws an Android app without an
 * emulator, and it can only be started through JUnit; nobody has to write a test for it.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
internal class ClipRunner(private val clip: Clip) {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun record() {
        val settings = ClipSettings()
        RuntimeEnvironment.setQualifiers(clip.qualifiers)
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app.packageManager).addActivityIfNotPresent(
            ComponentName(app.packageName, ComponentActivity::class.java.name),
        )
        val out = File(settings.folder.apply { mkdirs() }, "${clip.name}.mov")
        compose.mainClock.autoAdvance = false
        speaking(Locale.forLanguageTag(clip.locale)) {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                lateinit var activity: ComponentActivity
                scenario.onActivity { activity = it }
                ClipScript(compose, activity, clip, out, settings.ffmpeg).use {
                    clip.play(it)
                    it.finish()
                }
            }
        }
    }

    /** Compose Multiplatform and date formats read the language of the process, not of the app. */
    private fun speaking(language: Locale, block: () -> Unit) {
        val before = Locale.getDefault()
        val all = LocaleList.getDefault()
        try {
            Locale.setDefault(language)
            LocaleList.setDefault(LocaleList(language))
            block()
        } finally {
            Locale.setDefault(before)
            LocaleList.setDefault(all)
        }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun clips(): List<Clip> = ClipSettings().clips()
    }
}

/** What `storeVideoClips` runs. */
internal fun main() {
    try {
        ClipSettings().clips()
    } catch (e: IllegalStateException) {
        fail(e)
    } catch (e: IllegalArgumentException) {
        fail(e)
    }
    val core = JUnitCore()
    core.addListener(
        object : RunListener() {
            override fun testFinished(description: Description) =
                println(description.methodName.substringAfter('[').substringBefore(']'))
        },
    )
    val failures = core.run(ClipRunner::class.java).failures
    failures.forEach {
        System.err.println("${it.description.methodName}: ${it.trimmedTrace}")
    }
    // The app may have left threads running
    exitProcess(if (failures.isEmpty()) 0 else 1)
}

private fun fail(problem: Exception): Nothing {
    System.err.println(problem.message)
    exitProcess(1)
}
