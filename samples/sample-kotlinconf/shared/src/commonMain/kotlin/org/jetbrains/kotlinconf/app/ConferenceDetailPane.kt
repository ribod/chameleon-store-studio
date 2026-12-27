package org.jetbrains.kotlinconf.app

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.kotlinconf.ui.component.SpeakerCard
import sample_kotlinconf.shared.generated.resources.Res
import sample_kotlinconf.shared.generated.resources.app_back
import sample_kotlinconf.shared.generated.resources.app_detail_about
import sample_kotlinconf.shared.generated.resources.app_detail_empty_body
import sample_kotlinconf.shared.generated.resources.app_detail_empty_title
import sample_kotlinconf.shared.generated.resources.app_detail_speaker
import sample_kotlinconf.shared.generated.resources.app_save_session
import sample_kotlinconf.shared.generated.resources.app_saved_session

@Composable
internal fun ConferenceDetailPane(
    programSession: ProgramSession?,
    isSaved: Boolean,
    showBack: Boolean,
    wide: Boolean,
    palette: ConferencePalette,
    onBack: () -> Unit,
    onToggleSave: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (programSession == null) {
        Box(
            modifier = modifier.fillMaxSize().padding(32.dp).testTag("detail"),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(Res.string.app_detail_empty_title),
                    color = palette.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(Res.string.app_detail_empty_body),
                    color = palette.textSecondary,
                    fontSize = 14.sp,
                )
            }
        }
        return
    }

    val session = programSession.session
    val trackColor = palette.trackColor(programSession.trackKey)
    val saveBg by animateColorAsState(
        targetValue = if (isSaved) palette.accentSoft else palette.accent,
        animationSpec = tween(220),
        label = "save_bg",
    )
    val saveFg by animateColorAsState(
        targetValue = if (isSaved) palette.accent else palette.onAccent,
        animationSpec = tween(220),
        label = "save_fg",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (wide) 40.dp else 20.dp, vertical = 20.dp)
            .testTag("detail"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = if (wide) 680.dp else 900.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (showBack) {
                Row(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surfaceVariant)
                        .clickable(role = Role.Button, onClick = onBack)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("back"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = ConferenceIcons.ArrowBack,
                        contentDescription = null,
                        tint = palette.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(Res.string.app_back),
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = session.track,
                        color = trackColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = "${session.time} • ${session.room}",
                    color = palette.textMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Text(
                text = session.title,
                color = palette.textPrimary,
                fontSize = if (wide) 30.sp else 24.sp,
                lineHeight = if (wide) 36.sp else 30.sp,
                fontWeight = FontWeight.Bold,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(saveBg)
                    .border(
                        width = if (isSaved) 1.dp else 0.dp,
                        color = palette.accent,
                        shape = RoundedCornerShape(14.dp),
                    )
                    .clickable(role = Role.Button) { onToggleSave(programSession.tag) }
                    .padding(horizontal = 18.dp, vertical = 12.dp)
                    .testTag("save_session"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Crossfade(targetState = isSaved, animationSpec = tween(180), label = "save_icon") {
                    Icon(
                        imageVector = if (it) {
                            ConferenceIcons.BookmarkFilled
                        } else {
                            ConferenceIcons.Bookmark
                        },
                        contentDescription = null,
                        tint = saveFg,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.size(8.dp))
                Crossfade(targetState = isSaved, animationSpec = tween(180), label = "save_text") {
                    Text(
                        text = stringResource(
                            if (it) Res.string.app_saved_session else Res.string.app_save_session,
                        ),
                        color = saveFg,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(Res.string.app_detail_about),
                    color = palette.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = session.description,
                    color = palette.textSecondary,
                    fontSize = 15.sp,
                    lineHeight = 23.sp,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(Res.string.app_detail_speaker),
                    color = palette.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                SpeakerCard(
                    speaker = session.speaker,
                    containerColor = palette.surface,
                    borderColor = palette.border,
                    titleColor = palette.textPrimary,
                    subtitleColor = palette.textSecondary,
                    roleColor = trackColor,
                    avatarColor = palette.accent,
                )
            }
        }
    }
}
