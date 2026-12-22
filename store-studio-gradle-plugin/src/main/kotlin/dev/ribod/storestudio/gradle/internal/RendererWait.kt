package dev.ribod.storestudio.gradle.internal

import java.io.File
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * Waits for a renderer process until it exits or has written results for every id in [wantedIds].
 * Kills it on [totalTimeout], when the first image fails to land within [startupTimeout], or when
 * no new image lands within [stallTimeout] after progress has started. Progress is read from the
 * images (`<id>_<n>.png` under [imagesDir]) because the renderer writes the results file only once,
 * at the end of the batch. Returns the failure reason, or null when the process finished or
 * delivered everything.
 */
internal fun awaitRenderer(
    process: Process,
    resultsFile: File,
    imagesDir: File,
    wantedIds: Set<String>,
    stallTimeout: Duration,
    totalTimeout: Duration,
    pollMs: Long = 2000,
    startupTimeout: Duration = stallTimeout,
): String? {
    val started = System.currentTimeMillis()
    var lastProgressTime = started
    var landedCount = 0
    var resultsStamp = -1L to -1L
    var currentResults = emptyMap<String, ShotResult>()
    try {
        while (true) {
            if (System.currentTimeMillis() - started >= totalTimeout.toMillis()) {
                return if (process.isAlive) "timed out after ${totalTimeout.toMinutes()}m" else null
            }
            if (process.waitFor(pollMs, TimeUnit.MILLISECONDS)) return null

            // Only re-parse the results file when the renderer has written to it
            val stamp = resultsFile.lastModified() to resultsFile.length()
            if (stamp != resultsStamp) {
                resultsStamp = stamp
                currentResults = readLayoutlibResults(resultsFile)
            }
            if (currentResults.keys.containsAll(wantedIds)) return null

            val now = System.currentTimeMillis()
            val landed = imagesDir.walk().count {
                it.extension == "png" && it.name.substringBeforeLast('_') in wantedIds
            }
            if (landed > landedCount) {
                landedCount = landed
                lastProgressTime = now
            } else if (landedCount == 0) {
                if (now - started > startupTimeout.toMillis()) {
                    return "timed out during startup after ${startupTimeout.seconds}s " +
                        "(no screenshots rendered)"
                }
            } else if (now - lastProgressTime > stallTimeout.toMillis()) {
                return "stalled for ${stallTimeout.seconds}s"
            }
        }
    } finally {
        // Also runs when the build is cancelled or the wait throws, so no worker JVM is leaked
        if (process.isAlive) process.destroyForcibly()
    }
}
