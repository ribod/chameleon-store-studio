package dev.ribod.storestudio.idea.ui

import com.intellij.icons.AllIcons
import com.intellij.ide.BrowserUtil
import com.intellij.ide.actions.RevealFileAction
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.SimpleToolWindowPanel
import com.intellij.ui.OnePixelSplitter
import com.intellij.ui.components.JBScrollPane
import dev.ribod.storestudio.idea.gradle.StoreGradleTaskRunner
import dev.ribod.storestudio.idea.model.VideoEntry
import dev.ribod.storestudio.idea.model.VideoFile
import dev.ribod.storestudio.idea.model.VideoState
import dev.ribod.storestudio.idea.navigation.StoreStudioNavigator
import java.awt.Desktop
import javax.swing.Icon

/** Shows and plays the videos of the project; editing them happens in the Gradle preview. */
public class VideosPanel(private val project: Project, onRefreshRequested: () -> Unit) :
    SimpleToolWindowPanel(true, true) {

    internal val videos = videoTable()
    internal val files = videoFileTable()

    private val video: VideoEntry? get() = videos.selectedObject
    private val runnable: VideoEntry? get() = video?.takeIf { it.problem == null }
    private val file: VideoFile? get() = files.selectedObject
    private val exported: VideoFile? get() = file?.takeIf { it.state != VideoState.NOT_EXPORTED }

    init {
        videos.emptyText.text = "No videos yet. To make the first one, run in a module:"
        videos.emptyText.appendLine("storeVideoCreate --video=promo")
        files.emptyText.text = "Select a video to see its files"
        videos.selectionModel.addListSelectionListener { showFiles() }
        videos.onDoubleClick { video?.let { open(it) } }
        files.onDoubleClick { exported?.let(::play) }

        val actions = DefaultActionGroup(
            action("Play", AllIcons.Actions.Execute, {
                exported != null
            }) { exported?.let(::play) },
            action("Show in Files", AllIcons.Actions.MenuOpen, { exported != null }) {
                exported?.let { RevealFileAction.openFile(it.file) }
            },
            action("Open Editor", AllIcons.Actions.Edit, { runnable != null }) {
                runnable?.let { run(it, "storeVideoPreview", "--video=${it.name}") }
            },
            action("Export Video", AllIcons.ToolbarDecorator.Export, { runnable != null }) {
                runnable?.let {
                    run(it, "storeVideoExport", "--video=${it.name}", "--format=all")
                }
            },
            action("Export Selected File", AllIcons.Actions.Download, {
                runnable != null &&
                    file != null
            }) {
                val video = runnable ?: return@action
                val selected = file ?: return@action
                run(
                    video,
                    "storeVideoExport",
                    "--video=${video.name}",
                    "--locale=${selected.locale}",
                    *listOfNotNull(selected.format?.let { "--format=$it" }).toTypedArray(),
                )
            },
            action("Record Clips", AllIcons.Actions.StartDebugger, { video != null }) {
                video?.let { run(it, "storeVideoClips") }
            },
            action("Check", AllIcons.Actions.Checked, { video != null }) {
                video?.let { run(it, "storeVideoCheck") }
            },
            action("Refresh", AllIcons.Actions.Refresh, { true }) { onRefreshRequested() },
        )
        val bar = ActionManager.getInstance()
            .createActionToolbar("StoreStudioVideos", actions, true)
        bar.targetComponent = this
        toolbar = bar.component

        setContent(
            OnePixelSplitter(true, 0.6f).apply {
                firstComponent = JBScrollPane(videos)
                secondComponent = JBScrollPane(files)
            },
        )
    }

    public fun updateVideos(entries: List<VideoEntry>) {
        // Replacing the videos empties the file table for a moment, and with it its selection
        val selected = file?.let { it.locale to it.format }
        videos.replaceItems(entries) { it.jsonFile }
        showFiles()
        files.items.firstOrNull { it.locale to it.format == selected }
            ?.let { files.setSelection(listOf(it)) }
    }

    private fun showFiles() {
        files.replaceItems(video?.files.orEmpty()) { it.locale to it.format }
    }

    private fun open(video: VideoEntry) =
        StoreStudioNavigator.navigateToFile(project, video.jsonFile)

    private fun play(video: VideoFile) {
        ApplicationManager.getApplication().executeOnPooledThread {
            // Some Linux desktops have no "open with the default program" for Java
            runCatching { Desktop.getDesktop().open(video.file) }
                .onFailure { BrowserUtil.browse(video.file) }
        }
    }

    private fun run(video: VideoEntry, task: String, vararg options: String) {
        StoreGradleTaskRunner.runTask(
            project,
            video.moduleDir.absolutePath,
            task,
            options.toList(),
            failureMessage = "See the Run window. If it says that the task $task was not found, " +
                "${video.moduleName} has no video tasks: update the Chameleon Store Studio " +
                "Gradle plugin there.",
        )
    }

    private fun action(text: String, icon: Icon, enabled: () -> Boolean, perform: () -> Unit) =
        object : DumbAwareAction(text, null, icon) {
            // The selection of a table is only safe to read on the EDT
            override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT
            override fun update(e: AnActionEvent) {
                e.presentation.isEnabled = enabled()
            }
            override fun actionPerformed(e: AnActionEvent) = perform()
        }
}
