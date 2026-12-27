package dev.ribod.storestudio.gradle

import dev.ribod.storestudio.annotations.DeviceFamily
import dev.ribod.storestudio.annotations.StoreTarget
import dev.ribod.storestudio.gradle.dsl.StoreStudioExtension
import dev.ribod.storestudio.gradle.internal.AgpVideoClips
import dev.ribod.storestudio.gradle.tasks.StoreVideoClipsTask
import dev.ribod.storestudio.gradle.tasks.StoreVideoCommandTask
import dev.ribod.storestudio.gradle.tasks.StoreVideoTask
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.Usage
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.TaskProvider
import org.gradle.api.tasks.testing.Test

private const val KMP_LIBRARY = "com.android.kotlin.multiplatform.library"

internal fun registerVideoTasks(project: Project, extension: StoreStudioExtension) {
    val videos = extension.videos
    videos.devices.convention(extension.defaultDevices)
    val devices = clipDevices(extension)
    val locales = project.provider { extension.locales.names.ifEmpty { setOf("en-US") } }
    videos.testTask.convention(
        extension.variant.map {
            if (project.pluginManager.hasPlugin(KMP_LIBRARY)) {
                "testAndroidHostTest"
            } else {
                "test${it.replaceFirstChar(Char::uppercase)}UnitTest"
            }
        },
    )
    val program = videoProgram(project, extension)

    fun operation(
        task: String,
        name: String,
        description: String,
        configure: StoreVideoTask.() -> Unit = {},
    ): TaskProvider<StoreVideoTask> = project.tasks.register(task, StoreVideoTask::class.java) {
        it.group = "store studio"
        it.description = description
        it.program.from(program)
        it.directory.set(videos.directory)
        it.projectDirectory.set(project.rootDir)
        it.moduleDirectory.set(project.projectDir)
        it.index.set(project.layout.buildDirectory.file("store/videos/index.json"))
        it.maxHeapSize.set(videos.maxHeapSize)
        it.operation.set(name)
        it.configure()
    }

    operation("storeVideoCreate", "create", "Makes an empty video. Needs --video.") {
        fixed.set(locales.map { listOf("--locales", it.joinToString(",")) })
    }
    operation(
        "storeVideoPreview",
        "preview",
        "Starts the editor of a video and says its address.",
    ) {
        oneByOne.set(true)
    }
    operation("storeVideoCheck", "check", "Looks for mistakes in the videos.") {
        oneByOne.set(true)
    }
    operation("storeVideoExport", "render", "Exports the videos as MP4, in every language.") {
        oneByOne.set(true)
    }
    operation("storeVideoApprove", "approve", "Writes down how the videos are now, for Git.")
    operation("storeVideoVerify", "verify", "Fails when a video is not as it was approved.")
    operation("storeVideoSync", "sync", "Adds the languages and devices of storeStudio { }.") {
        fixed.set(
            locales.zip(devices) { locales, devices ->
                listOf(
                    "--locales",
                    locales.joinToString(","),
                    "--devices",
                    devices.joinToString(","),
                )
            },
        )
    }
    project.tasks.register("storeVideoCommand", StoreVideoCommandTask::class.java) {
        it.group = "store studio"
        it.description = "Writes the chameleon command, for everything else and for AI agents."
        it.program.from(program)
        it.directory.set(videos.directory)
        it.projectDirectory.set(project.rootDir)
        it.maxHeapSize.set(videos.maxHeapSize)
        it.outputDirectory.set(project.layout.buildDirectory.dir("store/videos/bin"))
    }
    val ffmpeg = project.layout.buildDirectory.file("store/videos/ffmpeg.txt")
    val tools =
        operation("storeVideoTools", "ffmpeg", "Prepares what the clips are recorded with.") {
            answer.set(ffmpeg)
        }
    val clips = registerClips(project, extension, devices, locales, tools, ffmpeg)
    // As with the screenshots, what is exported or approved is the app as it is now
    val needed =
        project.provider { listOf(clips).takeIf { usesClips(videos.directory) }.orEmpty() }
    listOf("storeVideoExport", "storeVideoApprove").forEach { name ->
        project.tasks.named(name) { it.dependsOn(needed) }
    }
    // And, like storeVerify, there is nothing to compare until something is approved
    val approved = videos.directory.file("../.store/videos.json")
    val compares = extension.baseline.required.map { it || approved.get().asFile.exists() }
    project.tasks.named("storeVideoVerify") { task ->
        task.dependsOn(compares.map { if (it) needed.get() else emptyList() })
        task.onlyIf("videos were approved with storeVideoApprove") { compares.get() }
    }
}

/** Whether a video names something that is recorded from the app. */
private fun usesClips(directory: DirectoryProperty): Boolean =
    directory.get().asFile.listFiles().orEmpty()
        .any { it.name.endsWith(".video.json") && "\"clips/" in it.readText() }

/** The same devices of the screenshots, with the ones of each store. */
private fun clipDevices(extension: StoreStudioExtension): Provider<List<String>> =
    extension.videos.devices.zip(extension.targets) { devices, targets ->
        val play = StoreTarget.PLAY_STORE in targets
        val apple = StoreTarget.APP_STORE in targets
        DeviceFamily.entries.filter { it in devices }.flatMap { family ->
            when (family) {
                DeviceFamily.PHONE -> listOfNotNull(
                    "phone".takeIf {
                        play
                    },
                    "iphone".takeIf { apple },
                )

                DeviceFamily.TABLET -> listOfNotNull(
                    "tablet".takeIf {
                        play
                    },
                    "ipad".takeIf { apple },
                )

                DeviceFamily.TABLET_7 -> listOf("tablet-7")

                DeviceFamily.DESKTOP -> listOf("laptop")

                DeviceFamily.WATCH -> listOf("watch")

                DeviceFamily.TV -> listOf("tv")

                DeviceFamily.AUTO -> listOf("car")

                DeviceFamily.XR -> listOf("xr")
            }
        }
    }

/** Downloaded only when a video task runs. A project can bring another one with dependencies. */
private fun videoProgram(project: Project, extension: StoreStudioExtension): Configuration =
    project.configurations.maybeCreate("storeStudioVideo").apply {
        isCanBeConsumed = false
        isCanBeResolved = true
        attributes {
            val objects = project.objects
            it.attribute(
                Usage.USAGE_ATTRIBUTE,
                objects.named(Usage::class.java, Usage.JAVA_RUNTIME),
            )
            it.attribute(
                Category.CATEGORY_ATTRIBUTE,
                objects.named(Category::class.java, Category.LIBRARY),
            )
        }
        defaultDependencies { dependencies ->
            val version = extension.pluginVersion.get()
            val natives =
                videoNatives(System.getProperty("os.name"), System.getProperty("os.arch"))
            (listOf("dev.ribod.storestudio:store-studio-video-cli:$version") + natives)
                .forEach { dependencies.add(project.dependencies.create(it)) }
        }
    }

/** ffmpeg and Skia for one kind of computer: the program is the same for all of them. */
internal fun videoNatives(os: String, arch: String): List<String> {
    val name = os.lowercase()
    val arm = arch in setOf("aarch64", "arm64")
    val (ffmpeg, skiko) = when {
        "mac" in name -> "macosx" to "macos"
        "win" in name -> "windows" to "windows"
        else -> "linux" to "linux"
    }
    val host = "$ffmpeg-${if (arm) "arm64" else "x86_64"}"
    val skia = "skiko-awt-runtime-$skiko-${if (arm) "arm64" else "x64"}"
    return listOf(
        "org.bytedeco:javacpp:${StoreStudioBuildConfig.JAVACPP_VERSION}:$host",
        "org.bytedeco:ffmpeg:${StoreStudioBuildConfig.FFMPEG_VERSION}:$host",
        "org.jetbrains.skiko:$skia:${StoreStudioBuildConfig.SKIKO_VERSION}",
    )
}

/** The clips are compiled with the unit tests, so they are recorded with their classes. */
private fun registerClips(
    project: Project,
    extension: StoreStudioExtension,
    devices: Provider<List<String>>,
    locales: Provider<Set<String>>,
    tools: TaskProvider<StoreVideoTask>,
    ffmpeg: Provider<RegularFile>,
): TaskProvider<StoreVideoClipsTask> {
    val videos = extension.videos
    val hasClips = AgpVideoClips.hasClips(project)
    return project.tasks.register("storeVideoClips", StoreVideoClipsTask::class.java) { task ->
        task.group = "store studio"
        task.description = "Records the clips on every device and in every language of the project."
        val unit = videos.testTask.flatMap { project.tasks.named(it, Test::class.java) }
        // Without the name of a module, Gradle runs it in all of them
        task.onlyIf("the module has clips in src/videos") { hasClips }
        // Only what the other task runs, not the task itself
        task.clipClasses.from(project.provider { unit.get().testClassesDirs })
        task.classpath = project.files(project.provider { unit.get().classpath })
        task.javaLauncher.set(unit.flatMap { it.javaLauncher })
        task.dependsOn(tools)
        task.ffmpeg.set(ffmpeg)
        task.heap.set(videos.maxHeapSize)
        task.clips.set(videos.directory.dir("clips"))
        task.devices.convention(devices.map { it.joinToString(",") })
        task.locales.convention(locales.map { it.joinToString(",") })
    }
}
