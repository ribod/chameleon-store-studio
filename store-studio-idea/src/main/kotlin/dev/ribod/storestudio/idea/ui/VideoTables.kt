package dev.ribod.storestudio.idea.ui

import com.intellij.ui.table.TableView
import com.intellij.util.ui.ColumnInfo
import com.intellij.util.ui.ListTableModel
import dev.ribod.storestudio.idea.model.VideoEntry
import dev.ribod.storestudio.idea.model.VideoFile
import dev.ribod.storestudio.idea.model.VideoState
import java.awt.event.MouseEvent
import javax.swing.ListSelectionModel

private fun <T> column(name: String, value: (T) -> String): ColumnInfo<T, String> =
    object : ColumnInfo<T, String>(name) {
        override fun valueOf(item: T): String = value(item)
    }

internal fun videoSummary(video: VideoEntry): String {
    video.problem?.let { return "Problem: $it" }
    val exported = video.files.count { it.state == VideoState.EXPORTED }
    val outdated = video.files.count { it.state == VideoState.OUT_OF_DATE }
    return when {
        outdated > 0 -> "${VideoState.OUT_OF_DATE.text} ($outdated of ${video.files.size})"
        exported == 0 -> VideoState.NOT_EXPORTED.text
        exported == video.files.size -> VideoState.EXPORTED.text
        else -> "${VideoState.EXPORTED.text} ($exported of ${video.files.size})"
    }
}

internal fun videoTable(): TableView<VideoEntry> = singleSelectionTable(
    column("Video") { it.name },
    column("State", ::videoSummary),
    column("Languages") { it.locales.joinToString() },
    column("Formats") { video ->
        if (video.problem != null) "" else (listOf("default") + video.formats).joinToString()
    },
    column("Size") { it.size },
    column("Length") { if (it.problem != null) "" else "${it.duration} s" },
    column("Module") { it.moduleName },
)

internal fun videoFileTable(): TableView<VideoFile> = singleSelectionTable(
    column("File") { it.file.name },
    column("Language") { it.locale },
    column("Format") { it.format ?: "default" },
    column("State") { it.state.text },
)

@Suppress("UNCHECKED_CAST")
private fun <T> singleSelectionTable(vararg columns: ColumnInfo<T, String>): TableView<T> =
    TableView(ListTableModel<T>(*(columns as Array<ColumnInfo<*, *>>))).apply {
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION)
    }

/** Replaces the rows and keeps the selected one: reloads happen on every file change. */
internal fun <T : Any> TableView<T>.replaceItems(items: List<T>, key: (T) -> Any) {
    val selected = selectedObject?.let(key)
    listTableModel.items = items
    (items.firstOrNull { key(it) == selected } ?: items.firstOrNull())
        ?.let { setSelection(listOf(it)) }
}

internal fun TableView<*>.onDoubleClick(action: () -> Unit) {
    addMouseListener(object : java.awt.event.MouseAdapter() {
        override fun mouseClicked(e: MouseEvent) {
            if (e.clickCount == 2 && rowAtPoint(e.point) >= 0) action()
        }
    })
}
