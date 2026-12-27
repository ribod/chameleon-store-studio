package dev.ribod.storestudio.gradle.tasks

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import java.io.File

/**
 * Writes the `chameleon` command for the videos of this module, for what has no task of its own and
 * for AI agents. It is only a small script: the program stays where Gradle downloaded it.
 */
@UntrackedTask(because = "it has paths of this computer")
public abstract class StoreVideoCommandTask : DefaultTask() {
    @get:Classpath
    public abstract val program: ConfigurableFileCollection

    @get:Internal
    public abstract val directory: DirectoryProperty

    @get:Internal
    public abstract val projectDirectory: DirectoryProperty

    @get:Input
    public abstract val maxHeapSize: Property<String>

    @get:OutputDirectory
    public abstract val outputDirectory: DirectoryProperty

    @TaskAction
    public fun run() {
        val java = File(System.getProperty("java.home"), "bin/java").path
        val words = listOf(
            java,
            "-Xmx${maxHeapSize.get()}",
            "-cp",
            program.asPath,
            "dev.ribod.storestudio.video.cli.MainKt",
        )
        val folders = listOf(
            "--dir",
            directory.get().asFile.path,
            "--project",
            projectDirectory.get().asFile.path,
        )
        val folder = outputDirectory.get().asFile.apply { mkdirs() }
        val sh = File(folder, "chameleon")
        sh.writeText("#!/bin/sh\nexec ${quoted(words)} \"\$@\" ${quoted(folders)}\n")
        sh.setExecutable(true)
        fun plain(all: List<String>) = all.joinToString(" ") { "\"$it\"" }
        File(folder, "chameleon.bat")
            .writeText("@echo off\r\n${plain(words)} %* ${plain(folders)}\r\n")
        logger.lifecycle(sh.path)
    }

    private fun quoted(words: List<String>) =
        words.joinToString(" ") { "'" + it.replace("'", "'\\''") + "'" }
}
