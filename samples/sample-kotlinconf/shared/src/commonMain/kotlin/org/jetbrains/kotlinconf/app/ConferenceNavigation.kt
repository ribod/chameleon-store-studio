package org.jetbrains.kotlinconf.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import sample_kotlinconf.shared.generated.resources.Res
import sample_kotlinconf.shared.generated.resources.app_nav_agenda
import sample_kotlinconf.shared.generated.resources.app_nav_plan
import sample_kotlinconf.shared.generated.resources.app_nav_speakers
import sample_kotlinconf.shared.generated.resources.app_title

internal enum class AppSection(val tag: String) {
    AGENDA("nav_agenda"),
    SPEAKERS("nav_speakers"),
    PLAN("nav_plan"),
}

@Composable
private fun AppSection.label(): String = stringResource(
    when (this) {
        AppSection.AGENDA -> Res.string.app_nav_agenda
        AppSection.SPEAKERS -> Res.string.app_nav_speakers
        AppSection.PLAN -> Res.string.app_nav_plan
    },
)

private fun AppSection.icon(selected: Boolean): ImageVector = when (this) {
    AppSection.AGENDA -> ConferenceIcons.Calendar
    AppSection.SPEAKERS -> ConferenceIcons.People
    AppSection.PLAN -> if (selected) ConferenceIcons.BookmarkFilled else ConferenceIcons.Bookmark
}

@Composable
internal fun ConferenceBottomBar(
    selected: AppSection,
    palette: ConferencePalette,
    onSelect: (AppSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.navContainer)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.divider))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            AppSection.entries.forEach { section ->
                val isSelected = section == selected
                val tint = if (isSelected) palette.accent else palette.textSecondary
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minWidth = 44.dp, minHeight = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) palette.accentSoft else palette.navContainer)
                        .clickable(role = Role.Tab) { onSelect(section) }
                        .padding(vertical = 8.dp)
                        .testTag(section.tag),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = section.icon(isSelected),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = section.label(),
                        color = tint,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ConferenceSideRail(
    selected: AppSection,
    palette: ConferencePalette,
    wide: Boolean,
    onSelect: (AppSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val railWidth = if (wide) 220.dp else 92.dp
    Row(modifier = modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(railWidth)
                .fillMaxHeight()
                .background(palette.navContainer)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = if (wide) 16.dp else 10.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = if (wide) Alignment.Start else Alignment.CenterHorizontally,
        ) {
            if (wide) {
                Text(
                    text = stringResource(Res.string.app_title),
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
            AppSection.entries.forEach { section ->
                val isSelected = section == selected
                val tint = if (isSelected) palette.accent else palette.textSecondary
                val bg = if (isSelected) palette.accentSoft else palette.navContainer
                if (wide) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(bg)
                            .clickable(role = Role.Tab) { onSelect(section) }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag(section.tag),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = section.icon(isSelected),
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = section.label(),
                            color = tint,
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(bg)
                            .clickable(role = Role.Tab) { onSelect(section) }
                            .padding(vertical = 8.dp)
                            .testTag(section.tag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = section.icon(isSelected),
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = section.label(),
                            color = tint,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(palette.divider))
    }
}
