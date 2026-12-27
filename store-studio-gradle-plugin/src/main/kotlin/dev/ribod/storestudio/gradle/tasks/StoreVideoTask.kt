package dev.ribod.storestudio.gradle.tasks

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import org.gradle.api.tasks.options.Option
import org.gradle.process.ExecOperations
import javax.inject.Inject

/**
 * Runs one operation of `chameleon video` in its own process: the plugin never loads the program
 * that draws. The videos can use anything of the app, so Gradle cannot know when one is up to date.
 */
@UntrackedTask(because = "a video can use any resource of the app")
public abstract class StoreVideoTask @Inject constructor(private val processes: ExecOperations) :
    DefaultTask() {
    @get:Classpath
    public abstract val program: ConfigurableFileCollection

    @get:Internal
    public abstract val directory: DirectoryProperty

    @get:Internal
    public abstract val projectDirectory: DirectoryProperty

    @get:Input
    public abstract val operation: Property<String>

    /** Options that do not depend on who runs the task. */
    @get:Input
    public abstract val fixed: ListProperty<String>

    /** Whether the operation works on one video at a time, so the task runs it for each one. */
    @get:Input
    public abstract val oneByOne: Property<Boolean>

    @get:Input
    public abstract val maxHeapSize: Property<String>

    @get:Optional
    @get:Input
    @get:Option(option = "video", description = "Name of the video. Every one by default")
    public abstract val video: Property<String>

    @get:Optional
    @get:Input
    @get:Option(option = "locale", description = "Only this language")
    public abstract val locale: Property<String>

    @get:Optional
    @get:Input
    @get:Option(option = "format", description = "One of the formats of the video, or all")
    public abstract val format: Property<String>

    @get:Optional
    @get:Input
    @get:Option(option = "for", description = "Platform it is for, for example youtube or tiktok")
    public abstract val platform: Property<String>

    /** Where to write the answer, for other tasks. The log by default. */
    @get:Internal
    public abstract val answer: RegularFileProperty

    /** Tells the IDE plugin where the videos are. */
    @get:Internal
    public abstract val index: RegularFileProperty

    /** Folder that [index] is relative to. */
    @get:Internal
    public abstract val moduleDirectory: DirectoryProperty

    init {
        fixed.convention(emptyList())
        oneByOne.convention(false)
    }

    @TaskAction
    public fun run() {
        val folder = directory.get().asFile
        val path = folder.relativeTo(moduleDirectory.get().asFile).invariantSeparatorsPath
        index.get().asFile.apply { parentFile.mkdirs() }.writeText(
            buildJsonObject {
                put("schemaVersion", 1)
                put("directory", path.ifEmpty { "." })
            }.toString(),
        )
        val names = when {
            video.isPresent -> listOf(video.get())

            !oneByOne.get() -> listOf(null)

            else -> folder.listFiles().orEmpty().map { it.name }.filter { it.endsWith(SUFFIX) }
                .map { it.removeSuffix(SUFFIX) }.sorted()
                .ifEmpty { throw GradleException("There are no videos in $folder") }
        }
        names.forEach { name ->
            val options = listOf(
                "video" to name,
                "locale" to locale.orNull,
                "format" to format.orNull,
                "for" to platform.orNull,
            ).filter {
                it.second != null
            }.flatMap { (option, value) -> listOf("--$option", value!!) }
            launch(listOf("video", operation.get()) + options + fixed.get())
        }
    }

    private fun launch(words: List<String>) {
        val target = answer.orNull?.asFile
        target?.parentFile?.mkdirs()
        val output = target?.outputStream()
        try {
            processes.javaexec { process ->
                process.classpath = program
                process.mainClass.set("dev.ribod.storestudio.video.cli.MainKt")
                process.maxHeapSize = maxHeapSize.get()
                process.args(words)
                process.args("--dir", directory.get().asFile.path)
                process.args("--project", projectDirectory.get().asFile.path)
                if (output != null) process.standardOutput = output
            }
        } finally {
            output?.close()
        }
    }

    private companion object {
        const val SUFFIX = ".video.json"
    }
}
