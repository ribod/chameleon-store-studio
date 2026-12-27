package dev.ribod.storestudio.video.cli

import java.io.File

/** Runs `storeVideoClips`, the Gradle task that records the functions with `@StoreVideoClip`. */
internal fun recordClips(folder: VideoFolder, args: Args): Outcome {
    val app = folder.resources?.root ?: throw VideoException("There is no app project to record")
    val windows = System.getProperty("os.name").startsWith("Windows")
    val name = if (windows) "gradlew.bat" else "gradlew"
    // An app inside a larger repository may use the one of the repository
    val gradle = generateSequence(app.canonicalFile) { it.parentFile }.map { File(it, name) }
        .firstOrNull { it.isFile } ?: throw VideoException("There is no $name in $app")
    val clips = File(folder.root, "clips")
    val started = System.currentTimeMillis()
    val task = args.optional("task") ?: "storeVideoClips"
    // It comes from the page or an assistant too, and Gradle has options that run other code
    if (!Regex("[A-Za-z0-9_:-]+").matches(task) || task.startsWith("-")) {
        throw VideoException("\"$task\" is not the name of a task")
    }
    val options = listOf("clip", "devices", "locales")
        .mapNotNull { name -> args.optional(name)?.let { "--$name=$it" } }
    val process = ProcessBuilder(listOf(gradle.path, task) + options + listOf("--rerun", "-q"))
        .directory(app).redirectErrorStream(true).start()
    process.outputStream.close()
    val said = process.inputStream.bufferedReader().readText()
    if (process.waitFor() !=
        0
    ) {
        throw VideoException(said.lines().takeLast(LINES).joinToString("\n"))
    }
    val new = clips.listFiles().orEmpty()
        .filter { it.extension == "mov" && it.lastModified() >= started / 1000 * 1000 }
    if (new.isEmpty()) throw VideoException("$task did not record anything in $clips")
    return Outcome(new.map { "clips/${it.name}" }.sorted().joinToString("\n"))
}

private const val LINES = 40
