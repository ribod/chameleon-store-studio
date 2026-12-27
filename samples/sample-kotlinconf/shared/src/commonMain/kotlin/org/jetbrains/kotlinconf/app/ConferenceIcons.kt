package org.jetbrains.kotlinconf.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Minimal 24x24 stroke-2 vector icons without external icon dependencies. */
internal object ConferenceIcons {

    val Calendar: ImageVector by lazy {
        strokeIcon("Calendar") {
            moveTo(5f, 4f); lineTo(19f, 4f)
            quadTo(21f, 4f, 21f, 6f); lineTo(21f, 19f)
            quadTo(21f, 21f, 19f, 21f); lineTo(5f, 21f)
            quadTo(3f, 21f, 3f, 19f); lineTo(3f, 6f)
            quadTo(3f, 4f, 5f, 4f); close()
            moveTo(3f, 9f); lineTo(21f, 9f)
            moveTo(8f, 2.5f); lineTo(8f, 5.5f)
            moveTo(16f, 2.5f); lineTo(16f, 5.5f)
        }
    }

    val People: ImageVector by lazy {
        strokeIcon("People") {
            moveTo(9f, 11f)
            arcToRelative(3.5f, 3.5f, 0f, true, true, 0.01f, 0f); close()
            moveTo(3f, 20f)
            quadTo(3f, 15f, 9f, 15f)
            quadTo(15f, 15f, 15f, 20f)
            moveTo(16.5f, 6.2f)
            arcToRelative(2.8f, 2.8f, 0f, true, true, 0f, 5.2f)
            moveTo(17.5f, 15.3f)
            quadTo(21f, 16f, 21f, 20f)
        }
    }

    val Bookmark: ImageVector by lazy {
        strokeIcon("Bookmark") {
            moveTo(6f, 4f); lineTo(18f, 4f)
            quadTo(19f, 4f, 19f, 5f); lineTo(19f, 20f)
            lineTo(12f, 15.5f); lineTo(5f, 20f); lineTo(5f, 5f)
            quadTo(5f, 4f, 6f, 4f); close()
        }
    }

    val BookmarkFilled: ImageVector by lazy {
        ImageVector.Builder("BookmarkFilled", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6f, 4f); lineTo(18f, 4f)
                quadTo(19f, 4f, 19f, 5f); lineTo(19f, 20f)
                lineTo(12f, 15.5f); lineTo(5f, 20f); lineTo(5f, 5f)
                quadTo(5f, 4f, 6f, 4f); close()
            }
        }.build()
    }

    val ArrowBack: ImageVector by lazy {
        strokeIcon("ArrowBack") {
            moveTo(19f, 12f); lineTo(5f, 12f)
            moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f)
        }
    }

    private fun strokeIcon(
        name: String,
        build: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = build,
        )
    }.build()
}
