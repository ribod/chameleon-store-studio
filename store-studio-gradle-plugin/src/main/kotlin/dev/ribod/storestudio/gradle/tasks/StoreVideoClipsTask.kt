package dev.ribod.storestudio.gradle.tasks

import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.options.Option
import org.gradle.work.DisableCachingByDefault
import java.io.File

/** Records the functions with `@StoreVideoClip`, in a process with the classes of the app. */
@DisableCachingByDefault(because = "clips are large and quick to record again")
public abstract class StoreVideoClipsTask : JavaExec() {
    /** Where the functions are looked for. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    public abstract val clipClasses: ConfigurableFileCollection

    @get:Input
    @get:Option(option = "devices", description = "Only these devices, separated by commas")
    public abstract val devices: Property<String>

    @get:Input
    @get:Option(option = "locales", description = "Only these languages, separated by commas")
    public abstract val locales: Property<String>

    @get:Optional
    @get:Input
    @get:Option(option = "clip", description = "Only these clips, separated by commas")
    public abstract val clip: Property<String>

    /** File that says where ffmpeg is. */
    @get:Internal
    public abstract val ffmpeg: RegularFileProperty

    @get:Internal
    public abstract val heap: Property<String>

    @get:OutputDirectory
    public abstract val clips: DirectoryProperty

    init {
        mainClass.set("dev.ribod.storestudio.videos.ClipRunnerKt")
        jvmArgs(
            "--enable-native-access=ALL-UNNAMED",
            "--add-opens=java.base/java.lang=ALL-UNNAMED",
            "--add-opens=java.base/java.util=ALL-UNNAMED",
            "--add-opens=java.base/java.io=ALL-UNNAMED",
            "--add-opens=java.base/java.lang.reflect=ALL-UNNAMED",
            "--add-opens=java.base/java.text=ALL-UNNAMED",
            "--add-opens=java.desktop/java.awt.font=ALL-UNNAMED",
            "-Djava.awt.headless=true",
        )
    }

    override fun exec() {
        val folder = clips.get().asFile
        // They can always be recorded again
        val ignore = File(folder, ".gitignore")
        if (!ignore.exists()) ignore.writeText("*\n")
        maxHeapSize = heap.get()
        systemProperty("storestudio.clips", folder.path)
        systemProperty("storestudio.ffmpeg", ffmpeg.get().asFile.readText().trim())
        systemProperty("storestudio.clip.classes", clipClasses.asPath)
        systemProperty("storestudio.clip.devices", devices.get())
        systemProperty("storestudio.clip.locales", locales.get())
        clip.orNull?.let { systemProperty("storestudio.clip.only", it) }
        isIgnoreExitValue = true
        super.exec()
        if (executionResult.get().exitValue != 0) {
            throw GradleException("The clips could not be recorded. The reason is above.")
        }
    }
}
