package dev.ribod.storestudio.gradle

import dev.ribod.storestudio.annotations.DeviceFamily
import dev.ribod.storestudio.annotations.StoreTarget
import dev.ribod.storestudio.gradle.dsl.StoreStudioExtension
import dev.ribod.storestudio.gradle.tasks.StoreVideoClipsTask
import dev.ribod.storestudio.gradle.tasks.StoreVideoTask
import org.gradle.testfixtures.ProjectBuilder
import org.gradle.testkit.runner.GradleRunner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Runs the video tasks with a small program that only says what it was asked. */
class StoreVideoTasksTest {
    @get:Rule
    val folder: TemporaryFolder = TemporaryFolder()

    private fun run(vararg arguments: String, config: String = DEFAULT_CONFIG): List<String> =
        build(*arguments, config = config).lines().filter { it.startsWith("ASKED ") }
            .map { it.removePrefix("ASKED video ").substringBefore(" --dir ") }

    private fun build(vararg arguments: String, config: String = DEFAULT_CONFIG): String {
        File(folder.root, "settings.gradle.kts").writeText("""rootProject.name = "videos"""")
        File(folder.root, "build.gradle.kts").writeText(
            """
            import dev.ribod.storestudio.annotations.DeviceFamily
            import dev.ribod.storestudio.annotations.StoreTarget
            plugins { java; id("dev.ribod.storestudio") }
            storeStudio {
                $config
            }
            dependencies { "storeStudioVideo"(sourceSets.main.get().output) }
            """.trimIndent(),
        )
        val source = File(folder.root, "src/main/java/dev/ribod/storestudio/video/cli/MainKt.java")
        source.parentFile.mkdirs()
        source.writeText(
            """
            package dev.ribod.storestudio.video.cli;
            public class MainKt {
                public static void main(String[] args) {
                    System.out.println("ASKED " + String.join(" ", args));
                }
            }
            """.trimIndent(),
        )
        return GradleRunner.create().withProjectDir(folder.root).withPluginClasspath()
            .withArguments(*arguments, "--configuration-cache").build()
            .output
    }

    @Test
    fun clipsAreRecordedBeforeTheVideosThatUseThem() {
        val video = File(folder.newFolder("videos"), "a.video.json")
        video.writeText("{}")
        assertFalse("storeVideoClips" in build("storeVideoExport", "--dry-run"))
        video.writeText("""{ "clips": { "app": { "src": "clips/app.mov" } } }""")
        assertFalse("storeVideoClips" in build("storeVideoVerify", "--dry-run"))
        File(folder.newFolder(".store"), "videos.json").writeText("{}")
        listOf("storeVideoExport", "storeVideoApprove", "storeVideoVerify").forEach {
            val tasks = build(it, "--dry-run")
            assertTrue(tasks, tasks.indexOf(":storeVideoClips ") in 0 until tasks.indexOf(":$it "))
        }
        assertFalse("storeVideoClips" in build("storeVideoCheck", "--dry-run"))
    }

    @Test
    fun aModuleWithoutClipsHasNothingToRecord() {
        val config = """videos { testTask.set("test") }"""
        val said = build("storeVideoClips", config = config)
        assertTrue(said, "Task :storeVideoClips SKIPPED" in said)
    }

    @Test
    fun exportsOneVideoOrEveryOne() {
        val videos = folder.newFolder("videos")
        listOf("b", "a").forEach { File(videos, "$it.video.json").writeText("{}") }
        assertEquals(
            listOf("render --video a --format wide", "render --video b --format wide"),
            run("storeVideoExport", "--format=wide"),
        )
        assertEquals(
            listOf("render --video b --locale es-MX --for youtube"),
            run("storeVideoExport", "--video=b", "--locale=es-MX", "--for=youtube"),
        )
        assertEquals(emptyList<String>(), run("storeVideoVerify"))
        File(folder.newFolder(".store"), "videos.json").writeText("{}")
        assertEquals(listOf("verify"), run("storeVideoVerify"))
        // The tab of the IDE reads this
        assertEquals(
            """{"schemaVersion":1,"directory":"videos"}""",
            File(folder.root, "build/store/videos/index.json").readText(),
        )
    }

    @Test
    fun theProjectSaysTheDevicesAndLanguages() {
        val asked = "--locales en-US,es-MX --devices phone,iphone,watch,tv"
        assertEquals(listOf("sync $asked"), run("storeVideoSync"))
        assertEquals(
            listOf("create --video promo --locales en-US,es-MX"),
            run("storeVideoCreate", "--video=promo"),
        )
        assertTrue(run("storeVideoTools").isEmpty())
        val answer = File(folder.root, "build/store/videos/ffmpeg.txt").readText()
        assertTrue(answer, answer.startsWith("ASKED video ffmpeg"))
    }

    @Test
    fun theCommandWorksOutsideGradle() {
        if ("win" in System.getProperty("os.name").lowercase()) return
        build("storeVideoCommand")
        val command = File(folder.root, "build/store/videos/bin/chameleon")
        val process = ProcessBuilder(command.path, "video", "add", "it's \$HOME").start()
        val said = process.inputStream.bufferedReader().readText()
        assertTrue(said, said.startsWith("ASKED video add it's \$HOME --dir "))
        assertTrue(said, "/videos --project " in said)
    }

    @Test
    fun theProgramGetsWhatDrawsInEachComputer() {
        fun names(os: String, arch: String) = videoNatives(os, arch).map { name ->
            name.split(':').let { if (it.size == 4) it[3] else it[1] }
        }
        assertEquals(
            listOf("macosx-arm64", "macosx-arm64", "skiko-awt-runtime-macos-arm64"),
            names("Mac OS X", "aarch64"),
        )
        assertEquals(
            listOf("linux-x86_64", "linux-x86_64", "skiko-awt-runtime-linux-x64"),
            names("Linux", "amd64"),
        )
        assertEquals("windows-x86_64", names("Windows 11", "amd64").first())
    }

    @Test
    fun videosDevicesOverrideDefaultDevicesInTasks() {
        val asked = run(
            "storeVideoSync",
            config = """
                defaultDevices.set(setOf(DeviceFamily.PHONE))
                videos {
                    testTask.set("test")
                    devices.set(setOf(DeviceFamily.DESKTOP, DeviceFamily.AUTO, DeviceFamily.XR))
                }
            """.trimIndent(),
        )
        assertEquals(listOf("sync --locales en-US --devices laptop,car,xr"), asked)
    }

    @Test
    fun videoDevicesInheritDefaultDevicesAndOwnDevicesWin() {
        val project = ProjectBuilder.builder().withProjectDir(folder.root).build()
        project.pluginManager.apply("dev.ribod.storestudio")
        val extension = project.extensions.getByType(StoreStudioExtension::class.java)
        val clips = project.tasks.getByName("storeVideoClips") as StoreVideoClipsTask
        val sync = project.tasks.getByName("storeVideoSync") as StoreVideoTask

        // Inherits defaultDevices (PHONE, TABLET) and both targets by default
        assertEquals("phone,iphone,tablet,ipad", clips.devices.get())
        assertEquals("en-US", clips.locales.get())
        assertEquals(
            listOf("--locales", "en-US", "--devices", "phone,iphone,tablet,ipad"),
            sync.fixed.get(),
        )

        // Changing defaultDevices propagates when videos.devices is unset
        extension.defaultDevices.set(setOf(DeviceFamily.WATCH, DeviceFamily.TV))
        assertEquals("watch,tv", clips.devices.get())

        // Setting videos.devices overrides defaultDevices
        extension.videos.devices.set(setOf(DeviceFamily.PHONE, DeviceFamily.DESKTOP))
        assertEquals("phone,iphone,laptop", clips.devices.get())
        assertEquals(
            listOf("--locales", "en-US", "--devices", "phone,iphone,laptop"),
            sync.fixed.get(),
        )
    }

    @Test
    fun eachTargetCombinationProducesExpectedDeviceIds() {
        fun resolved(targets: Set<StoreTarget>): Pair<String, List<String>> {
            val project = ProjectBuilder.builder().withProjectDir(folder.newFolder()).build()
            project.pluginManager.apply("dev.ribod.storestudio")
            val extension = project.extensions.getByType(StoreStudioExtension::class.java)
            extension.targets.set(targets)
            extension.videos.devices.set(DeviceFamily.entries.toSet())
            val clips = project.tasks.getByName("storeVideoClips") as StoreVideoClipsTask
            val sync = project.tasks.getByName("storeVideoSync") as StoreVideoTask
            return clips.devices.get() to sync.fixed.get()
        }

        val both = "phone,iphone,tablet,ipad,tablet-7,laptop,watch,tv,car,xr"
        assertEquals(
            both to listOf("--locales", "en-US", "--devices", both),
            resolved(setOf(StoreTarget.PLAY_STORE, StoreTarget.APP_STORE)),
        )

        val playOnly = "phone,tablet,tablet-7,laptop,watch,tv,car,xr"
        assertEquals(
            playOnly to listOf("--locales", "en-US", "--devices", playOnly),
            resolved(setOf(StoreTarget.PLAY_STORE)),
        )

        val appStoreOnly = "iphone,ipad,tablet-7,laptop,watch,tv,car,xr"
        assertEquals(
            appStoreOnly to listOf("--locales", "en-US", "--devices", appStoreOnly),
            resolved(setOf(StoreTarget.APP_STORE)),
        )

        val none = "tablet-7,laptop,watch,tv,car,xr"
        assertEquals(
            none to listOf("--locales", "en-US", "--devices", none),
            resolved(emptySet()),
        )
    }

    private companion object {
        val DEFAULT_CONFIG = """
            videos { testTask.set("test") }
            defaultDevices.set(setOf(DeviceFamily.WATCH, DeviceFamily.PHONE, DeviceFamily.TV))
            locales { register("en-US"); register("es-MX") }
        """.trimIndent()
    }
}
