package dev.ribod.storestudio.video.cli

import java.io.File
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream
import kotlin.system.exitProcess

private const val HELP = """chameleon video <operation> [--dir <videos folder>]
chameleon mcp [--dir <videos folder>]

The videos folder is ./videos, or the current one if it has *.video.json files. Texts and pictures
of the app come from the Gradle project around it; --project <folder> says another one.
"""

fun main(args: Array<String>) {
    val words = args.toMutableList()
    exitProcess(
        try {
            run(words)
        } catch (e: VideoException) {
            System.err.println(e.message)
            1
        },
    )
}

private fun run(words: MutableList<String>): Int {
    val folder = VideoFolder(takeFolder(words), takeOption(words, "--project"))
    // UTF-8 whatever the terminal says, because the answers have accents
    val out = PrintStream(FileOutputStream(FileDescriptor.out), true, "UTF-8")
    when (words.removeFirstOrNull()) {
        "mcp" -> {
            System.setOut(System.err) // only answers may go to the standard output
            McpServer(folder, version()).serve(System.`in`, out)
        }

        "video" -> {
            val name = words.removeFirstOrNull()
            val operation = OPERATIONS.firstOrNull { it.name == name }
            if (operation == null || "--help" in words) {
                out.println(operation?.let(Args::usage) ?: help())
                return if (operation == null && name != null && name != "--help") 1 else 0
            }
            val outcome = operation.run(folder, Args.parse(operation, words))
            out.println(outcome.text)
            if (outcome.keepsRunning) {
                System.err.println("Press Ctrl+C to stop")
                Thread.currentThread().join()
            }
        }

        else -> out.println(help())
    }
    return 0
}

private fun help() =
    HELP + "\n" + OPERATIONS.joinToString("\n") { "  %-11s %s".format(it.name, it.description) }

private fun takeOption(words: MutableList<String>, name: String): File? {
    val option = words.indexOf(name)
    if (option < 0) return null
    val folder = words.getOrNull(option + 1) ?: throw VideoException("$name needs a folder")
    repeat(2) { words.removeAt(option) }
    return File(folder)
}

private fun takeFolder(words: MutableList<String>): File {
    takeOption(words, "--dir")?.let { return it }
    val here = File(".").canonicalFile
    val hasVideos = here.listFiles().orEmpty().any { it.name.endsWith(VideoFolder.SUFFIX) }
    return if (hasVideos) here else File(here, "videos")
}

private fun version() = VideoFolder::class.java.`package`?.implementationVersion ?: "dev"
