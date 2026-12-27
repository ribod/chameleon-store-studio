package dev.ribod.storestudio.videos

import android.content.res.Configuration
import dev.ribod.storestudio.annotations.DeviceFamily
import dev.ribod.storestudio.annotations.StoreTarget
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.bytedeco.javacpp.Loader
import org.junit.AfterClass
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.ClassRule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.JUnitCore
import java.io.File
import java.util.Locale

/** Records the functions of `TestClips.kt` once and looks at what came out. */
class ClipRunnerTest {
    /** Red, green, blue and alpha of a point at a second. */
    private fun pixel(name: String, second: Double, x: Int, y: Int): List<Int> {
        val process = ProcessBuilder(
            ffmpeg, "-v", "error", "-ss", "$second", "-i", File(folder.root, name).path,
            "-frames:v", "1", "-vf", "format=rgba,crop=1:1:$x:$y", "-f", "rawvideo", "-",
        ).start()
        return process.inputStream.readBytes().map { it.toInt() and 255 }
    }

    private fun notes(name: String) =
        Json.parseToJsonElement(File(folder.root, "$name.clip.json").readText()).jsonObject

    @Test
    fun `a tap changes the screen and the element is followed`() {
        assertArrayEquals(
            intArrayOf(255, 0, 0, 0, 0, 255),
            (
                pixel("app-en-US.mov", 0.5, 150, 300).take(3) +
                    pixel("app-en-US.mov", 0.5, 20, 80).take(3)
                )
                .toIntArray(),
        )
        assertEquals(listOf(0, 0, 255), pixel("app-en-US.mov", 1.5, 20, 280).take(3))
        val notes = notes("app-en-US")
        assertEquals("1.0", notes["marks"]!!.jsonObject["tap"].toString())
        val keys = notes["zones"]!!.jsonObject["button"]!!.jsonArray
            .map { key -> key.jsonArray.map { it.jsonPrimitive.double } }
        // 28 dp of status bar, and 100 dp more after the tap
        assertEquals(listOf(0.0, 0.0, 0.14, 0.5, 0.25), keys.first())
        assertEquals(listOf(0.0, 0.64, 0.5, 0.25), keys.last().drop(1))
    }

    @Test
    fun `dialogs and menus are where they ask to be`() {
        fun zone(tag: String) = notes("windows-en-US")["zones"]!!.jsonObject[tag]!!.jsonArray
            .last().jsonArray.map { it.jsonPrimitive.double }.drop(1)
        assertEquals(listOf(0.4, 0.4, 0.2, 0.2), zone("dialog"))
        assertEquals(listOf(0.05, 0.75, 0.1, 0.1), zone("menu"))
        assertEquals(listOf(255, 0, 0), pixel("windows-en-US.mov", 0.4, 100, 100).take(3))
    }

    @Test
    fun `art can be transparent and keeps its colour`() {
        assertEquals(0, pixel("art-en-US.mov", 0.0, 80, 80)[3])
        val (r, g, b, a) = pixel("art-en-US.mov", 0.0, 20, 20)
        assertEquals(listOf(0, 0), listOf(r, b))
        assertEquals(255.0, g.toDouble(), 3.0)
        assertEquals(128.0, a.toDouble(), 2.0)
    }

    @Test
    fun `the whole process speaks the language of the clip and only while it records`() {
        assertEquals("es-419 es_419", System.getProperty("seen.language"))
        assertEquals(before, Locale.getDefault())
    }

    @Test
    fun `every device tells the app what it is and leaves its name in the notes`() {
        for (device in ClipDevice.entries) {
            val mode = when (device) {
                ClipDevice.LAPTOP -> Configuration.UI_MODE_TYPE_DESK
                ClipDevice.WATCH -> Configuration.UI_MODE_TYPE_WATCH
                ClipDevice.TV -> Configuration.UI_MODE_TYPE_TELEVISION
                ClipDevice.CAR -> Configuration.UI_MODE_TYPE_CAR
                ClipDevice.XR -> Configuration.UI_MODE_TYPE_VR_HEADSET
                else -> Configuration.UI_MODE_TYPE_NORMAL
            }
            assertEquals(
                "${device.screen.widthDp}, $mode, ${device == ClipDevice.WATCH}, true",
                System.getProperty("seen.${device.id}"),
            )
            assertEquals("\"${device.id}\"", "${notes("on-${device.id}-en-US")["device"]}")
        }
    }

    @Test
    fun `it records what the project and the functions agree on`() {
        fun names(vararg asked: Pair<String, String>) = ClipSettings {
            asked.toMap()[it] ?: System.getProperty(it)
        }.clips().map { it.name }
        val devices = "storestudio.clip.devices"
        val only = "storestudio.clip.only"
        assertEquals(
            listOf(
                "app-en-US",
                "art-en-US",
                "language-watch-es-419",
                "on-phone-en-US",
                "on-watch-en-US",
                "play-phone-en-US",
                "windows-en-US",
            ),
            names(devices to "phone, watch").sorted(),
        )
        assertEquals(
            listOf("apple-iphone-en-US", "apple-ipad-en-US", "apple-laptop-en-US"),
            names(only to "apple"),
        )
        assertEquals(
            listOf("play-phone-en-US", "play-tablet-en-US"),
            names(only to "play"),
        )
        assertEquals(listOf("on-tv-en-US"), names(devices to "tv", only to "on"))
        val unknown = assertThrows(IllegalStateException::class.java) { names(only to "nope") }
        assertEquals(
            "There is no clip \"nope\": [app, apple, art, language, on, play, windows]",
            unknown.message,
        )
        val removed = assertThrows(IllegalArgumentException::class.java) {
            names(devices to "watch-square")
        }
        assertTrue(
            removed.message,
            removed.message!!.startsWith("There is no device \"watch-square\""),
        )
        val none = assertThrows(IllegalStateException::class.java) {
            names(devices to "tv", only to "language")
        }
        assertTrue(none.message, none.message!!.startsWith("There is nothing to record"))
    }

    @Test
    fun `device families and store targets filter clip devices as expected`() {
        fun matching(
            devices: Array<DeviceFamily> = emptyArray(),
            targets: Array<StoreTarget> = emptyArray(),
        ) = ClipDevice.entries.filter { it.matches(devices, targets) }.map { it.id }

        assertEquals(
            listOf(
                "phone", "iphone", "tablet-7", "tablet", "ipad", "laptop", "watch", "tv", "car",
                "xr",
            ),
            matching(),
        )
        assertEquals(
            listOf("phone", "iphone"),
            matching(devices = arrayOf(DeviceFamily.PHONE)),
        )
        assertEquals(
            listOf("phone"),
            matching(
                devices = arrayOf(DeviceFamily.PHONE),
                targets = arrayOf(StoreTarget.PLAY_STORE),
            ),
        )
        assertEquals(
            listOf("iphone"),
            matching(
                devices = arrayOf(DeviceFamily.PHONE),
                targets = arrayOf(StoreTarget.APP_STORE),
            ),
        )
        assertEquals(
            listOf("tablet", "ipad"),
            matching(devices = arrayOf(DeviceFamily.TABLET)),
        )
        assertEquals(
            listOf("tablet"),
            matching(
                devices = arrayOf(DeviceFamily.TABLET),
                targets = arrayOf(StoreTarget.PLAY_STORE),
            ),
        )
        assertEquals(
            listOf("ipad"),
            matching(
                devices = arrayOf(DeviceFamily.TABLET),
                targets = arrayOf(StoreTarget.APP_STORE),
            ),
        )
        // Families without an App Store equivalent are kept whatever targets says
        val storeNeutral = arrayOf(
            DeviceFamily.TABLET_7,
            DeviceFamily.DESKTOP,
            DeviceFamily.WATCH,
            DeviceFamily.TV,
            DeviceFamily.AUTO,
            DeviceFamily.XR,
        )
        val storeNeutralIds = listOf("tablet-7", "laptop", "watch", "tv", "car", "xr")
        assertEquals(
            storeNeutralIds,
            matching(devices = storeNeutral, targets = arrayOf(StoreTarget.PLAY_STORE)),
        )
        assertEquals(
            storeNeutralIds,
            matching(devices = storeNeutral, targets = arrayOf(StoreTarget.APP_STORE)),
        )
        assertEquals(
            listOf("phone", "tablet-7", "tablet", "laptop", "watch", "tv", "car", "xr"),
            matching(targets = arrayOf(StoreTarget.PLAY_STORE)),
        )
        assertEquals(
            listOf("iphone", "tablet-7", "ipad", "laptop", "watch", "tv", "car", "xr"),
            matching(targets = arrayOf(StoreTarget.APP_STORE)),
        )
    }

    companion object {
        @get:ClassRule
        @JvmStatic
        val folder = TemporaryFolder()

        private val ffmpeg by lazy { Loader.load(org.bytedeco.ffmpeg.ffmpeg::class.java) }
        private val before = Locale.getDefault()
        private val classes = ClipRunnerTest::class.java.protectionDomain.codeSource.location
        private val settings by lazy {
            mapOf(
                "storestudio.clips" to folder.root.path,
                "storestudio.ffmpeg" to ffmpeg,
                "storestudio.clip.classes" to File(classes.toURI()).path,
                "storestudio.clip.devices" to ClipDevice.entries.joinToString(",") { it.id },
                "storestudio.clip.locales" to "en-US,es-419",
            )
        }

        @BeforeClass
        @JvmStatic
        fun record() {
            settings.forEach(System::setProperty)
            val result = JUnitCore().run(ClipRunner::class.java)
            assertEquals(result.failures.joinToString { it.trimmedTrace }, 0, result.failureCount)
        }

        @AfterClass
        @JvmStatic
        fun clean() = settings.keys.forEach(System::clearProperty)
    }
}
