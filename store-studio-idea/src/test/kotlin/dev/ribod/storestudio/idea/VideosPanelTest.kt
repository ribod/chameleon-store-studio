package dev.ribod.storestudio.idea

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import dev.ribod.storestudio.idea.io.VideoReader
import dev.ribod.storestudio.idea.ui.VideosPanel
import java.io.File

class VideosPanelTest : BasePlatformTestCase() {

    fun testShowsTheFilesOfTheSelectedVideoAndKeepsTheSelectionOnReload() {
        val basePath = requireNotNull(project.basePath)
        val videos = File(basePath, "clip/videos").apply { mkdirs() }
        File(videos, "a.video.json").writeText("broken")
        File(videos, "b.video.json").writeText(
            """{"id":"b","size":"1x1","duration":1,"locales":["en-US","es-419"]}""",
        )
        try {
            val entries = VideoReader.loadAll(project)
            assertEquals(listOf(":clip", ":clip"), entries.map { it.moduleName })
            val panel = VideosPanel(project) {}

            panel.updateVideos(entries)
            assertEquals(0, panel.files.rowCount)

            panel.videos.setSelection(listOf(entries[1]))
            panel.files.setSelection(listOf(entries[1].files[1]))
            panel.updateVideos(VideoReader.loadAll(project))

            assertEquals("b", panel.videos.selectedObject?.name)
            assertEquals("es-419", panel.files.selectedObject?.locale)
        } finally {
            File(basePath, "clip").deleteRecursively()
        }
    }

    fun testLoadsModuleUsingCustomDirectoryFromIndexJson() {
        val basePath = requireNotNull(project.basePath)
        val module = File(basePath, "custom")
        File(module, "build/store/videos").mkdirs()
        File(module, "build/store/videos/index.json").writeText(
            """{"schemaVersion":1,"directory":"marketing"}""",
        )
        File(module, "marketing").mkdirs()
        File(module, "marketing/teaser.video.json").writeText(
            """{"id":"teaser","size":"1x1","duration":2,"locales":["en-US"]}""",
        )
        try {
            val entries = VideoReader.loadAll(project)
            assertEquals(listOf(":custom"), entries.map { it.moduleName })
            assertEquals(listOf("teaser"), entries.map { it.name })
        } finally {
            module.deleteRecursively()
        }
    }
}
