package dev.ribod.storestudio.buildlogic

/** How ffmpeg and Skia name the computer that builds. */
object HostNatives {
    private val os = System.getProperty("os.name").lowercase()
    private val arm = System.getProperty("os.arch") in setOf("aarch64", "arm64")

    val ffmpeg: String = when {
        "mac" in os -> "macosx"
        "win" in os -> "windows"
        else -> "linux"
    } + if (arm) "-arm64" else "-x86_64"

    val skiko: String = when {
        "mac" in os -> "macos"
        "win" in os -> "windows"
        else -> "linux"
    } + if (arm) "-arm64" else "-x64"
}
