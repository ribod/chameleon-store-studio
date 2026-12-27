package org.jetbrains.kotlinconf.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.kotlinconf.theme.KotlinConfTheme
import org.jetbrains.kotlinconf.ui.component.SessionCard
import org.jetbrains.kotlinconf.ui.component.SpeakerCard
import sample_kotlinconf.shared.generated.resources.Res
import sample_kotlinconf.shared.generated.resources.app_day_1
import sample_kotlinconf.shared.generated.resources.app_day_2
import sample_kotlinconf.shared.generated.resources.app_nav_agenda
import sample_kotlinconf.shared.generated.resources.app_nav_plan
import sample_kotlinconf.shared.generated.resources.app_nav_speakers
import sample_kotlinconf.shared.generated.resources.app_plan_count
import sample_kotlinconf.shared.generated.resources.app_plan_empty_body
import sample_kotlinconf.shared.generated.resources.app_plan_empty_title
import sample_kotlinconf.shared.generated.resources.app_title

@Composable
fun ConferenceApp(modifier: Modifier = Modifier, dark: Boolean = true) {
    val palette = remember(dark) { conferencePalette(dark) }
    val program = loadConferenceProgram()
    var section by remember { mutableStateOf(AppSection.AGENDA) }
    var selectedDay by remember { mutableIntStateOf(1) }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var savedTags by remember { mutableStateOf(setOf<String>()) }

    val toggleSave: (String) -> Unit = { tag ->
        savedTags = if (tag in savedTags) savedTags - tag else savedTags + tag
    }
    val selectedSession = program.sessions.firstOrNull { it.tag == selectedTag }

    KotlinConfTheme(darkTheme = dark) {
        BoxWithConstraints(
            modifier = modifier.fillMaxSize().background(palette.background),
        ) {
            val isSplit = maxWidth >= 720.dp
            val isDesktop = maxWidth >= 1200.dp
            val detailForSplit = selectedSession ?: program.sessions.firstOrNull()

            if (!isSplit) {
                Column(modifier = Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = selectedSession,
                        transitionSpec = {
                            if (targetState != null) {
                                (slideInHorizontally { it / 4 } + fadeIn()) togetherWith fadeOut()
                            } else {
                                fadeIn() togetherWith (slideOutHorizontally { it / 4 } + fadeOut())
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .windowInsetsPadding(WindowInsets.safeDrawing),
                        label = "compact_content",
                    ) { active ->
                        if (active != null) {
                            ConferenceDetailPane(
                                programSession = active,
                                isSaved = active.tag in savedTags,
                                showBack = true,
                                wide = false,
                                palette = palette,
                                onBack = { selectedTag = null },
                                onToggleSave = toggleSave,
                            )
                        } else {
                            SectionListPane(
                                section = section,
                                program = program,
                                selectedDay = selectedDay,
                                savedTags = savedTags,
                                selectedTag = null,
                                showAppTitle = true,
                                palette = palette,
                                onSelectDay = { selectedDay = it },
                                onSelectSession = { selectedTag = it },
                            )
                        }
                    }
                    ConferenceBottomBar(
                        selected = section,
                        palette = palette,
                        onSelect = {
                            section = it
                            selectedTag = null
                        },
                    )
                }
            } else {
                Row(modifier = Modifier.fillMaxSize()) {
                    ConferenceSideRail(
                        selected = section,
                        palette = palette,
                        wide = isDesktop,
                        onSelect = { section = it },
                    )
                    if (section == AppSection.SPEAKERS) {
                        SectionListPane(
                            section = section,
                            program = program,
                            selectedDay = selectedDay,
                            savedTags = savedTags,
                            selectedTag = null,
                            showAppTitle = !isDesktop,
                            palette = palette,
                            onSelectDay = { selectedDay = it },
                            onSelectSession = { selectedTag = it },
                            modifier = Modifier
                                .weight(1f)
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                                .padding(horizontal = if (isDesktop) 32.dp else 0.dp),
                        )
                    } else {
                        SectionListPane(
                            section = section,
                            program = program,
                            selectedDay = selectedDay,
                            savedTags = savedTags,
                            selectedTag = detailForSplit?.tag,
                            showAppTitle = !isDesktop,
                            palette = palette,
                            onSelectDay = { selectedDay = it },
                            onSelectSession = { selectedTag = it },
                            modifier = Modifier
                                .width(if (isDesktop) 420.dp else 330.dp)
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.safeDrawing),
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(palette.divider),
                        )
                        ConferenceDetailPane(
                            programSession = detailForSplit,
                            isSaved = detailForSplit?.tag in savedTags,
                            showBack = false,
                            wide = isDesktop,
                            palette = palette,
                            onBack = {},
                            onToggleSave = toggleSave,
                            modifier = Modifier
                                .weight(1f)
                                .windowInsetsPadding(WindowInsets.safeDrawing),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionListPane(
    section: AppSection,
    program: ConferenceProgram,
    selectedDay: Int,
    savedTags: Set<String>,
    selectedTag: String?,
    showAppTitle: Boolean,
    palette: ConferencePalette,
    onSelectDay: (Int) -> Unit,
    onSelectSession: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Column(modifier = Modifier.padding(top = 16.dp, bottom = 12.dp)) {
            if (showAppTitle) {
                Text(
                    text = stringResource(Res.string.app_title),
                    color = palette.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = stringResource(
                    when (section) {
                        AppSection.AGENDA -> Res.string.app_nav_agenda
                        AppSection.SPEAKERS -> Res.string.app_nav_speakers
                        AppSection.PLAN -> Res.string.app_nav_plan
                    },
                ),
                color = palette.textPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            if (section == AppSection.PLAN && savedTags.isNotEmpty()) {
                Text(
                    text = pluralStringResource(
                        Res.plurals.app_plan_count,
                        savedTags.size,
                        savedTags.size,
                    ),
                    color = palette.textMuted,
                    fontSize = 13.sp,
                )
            }
        }
        if (section == AppSection.AGENDA) {
            Row(
                modifier = Modifier.padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DayChip(1, stringResource(Res.string.app_day_1), selectedDay == 1, palette, onSelectDay)
                DayChip(2, stringResource(Res.string.app_day_2), selectedDay == 2, palette, onSelectDay)
            }
        }
        when (section) {
            AppSection.AGENDA -> {
                val dayItems = program.sessions.filter { it.day == selectedDay }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 20.dp),
                ) {
                    items(dayItems, key = { it.tag }) { item ->
                        val isSelected = item.tag == selectedTag
                        SessionCard(
                            session = item.session,
                            containerColor = if (isSelected) palette.accentSoft else palette.surface,
                            borderColor = if (isSelected) palette.accent else palette.border,
                            titleColor = palette.textPrimary,
                            subtitleColor = palette.textSecondary,
                            metaColor = palette.textMuted,
                            chipBackground = palette.surfaceVariant,
                            accentColor = palette.trackColor(item.trackKey),
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(role = Role.Button) { onSelectSession(item.tag) }
                                .testTag(item.tag),
                        )
                    }
                }
            }
            AppSection.SPEAKERS -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 20.dp),
                ) {
                    items(program.speakers, key = { it.first }) { (tag, speaker) ->
                        SpeakerCard(
                            speaker = speaker,
                            containerColor = palette.surface,
                            borderColor = palette.border,
                            titleColor = palette.textPrimary,
                            subtitleColor = palette.textSecondary,
                            roleColor = palette.accent,
                            avatarColor = palette.accent,
                            modifier = Modifier.testTag(tag),
                        )
                    }
                }
            }
            AppSection.PLAN -> {
                val saved = program.sessions.filter { it.tag in savedTags }
                if (saved.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                            .padding(24.dp)
                            .testTag("plan_list"),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(Res.string.app_plan_empty_title),
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = stringResource(Res.string.app_plan_empty_body),
                                color = palette.textSecondary,
                                fontSize = 14.sp,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 20.dp),
                        modifier = Modifier.testTag("plan_list"),
                    ) {
                        items(saved, key = { it.tag }) { item ->
                            SessionCard(
                                session = item.session,
                                containerColor = palette.surface,
                                borderColor = palette.border,
                                titleColor = palette.textPrimary,
                                subtitleColor = palette.textSecondary,
                                metaColor = palette.textMuted,
                                chipBackground = palette.surfaceVariant,
                                accentColor = palette.trackColor(item.trackKey),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(role = Role.Button) { onSelectSession(item.tag) }
                                    .testTag(item.tag),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayChip(
    day: Int,
    label: String,
    selected: Boolean,
    palette: ConferencePalette,
    onSelect: (Int) -> Unit,
) {
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 72.dp, minHeight = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) palette.accent else palette.surfaceVariant)
            .clickable(role = Role.Tab) { onSelect(day) }
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .testTag("day_$day"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) palette.onAccent else palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
