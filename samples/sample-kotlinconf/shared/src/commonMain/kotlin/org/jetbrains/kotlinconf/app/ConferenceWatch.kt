package org.jetbrains.kotlinconf.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.kotlinconf.theme.KotlinConfTheme
import sample_kotlinconf.shared.generated.resources.Res
import sample_kotlinconf.shared.generated.resources.watch_next
import sample_kotlinconf.shared.generated.resources.watch_save
import sample_kotlinconf.shared.generated.resources.watch_saved

/** The next talk on the wrist: a tap on the text shows the following one. */
@Composable
fun ConferenceWatch(modifier: Modifier = Modifier) {
    val palette = remember { conferencePalette(dark = true) }
    val program = loadConferenceProgram()
    var index by remember { mutableIntStateOf(0) }
    var saved by remember { mutableStateOf(setOf<String>()) }
    KotlinConfTheme(darkTheme = true) {
        Column(
            modifier.fillMaxSize().background(Color.Black)
                .padding(horizontal = 26.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(Res.string.watch_next),
                color = palette.trackColor("keynote"),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            AnimatedContent(program.sessions[index], label = "talk") { talk ->
                Column(
                    Modifier.clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) {
                            index = (index + 1) % program.sessions.size
                        }
                        .testTag("session_2"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        talk.session.title,
                        Modifier.padding(vertical = 4.dp).height(60.dp).wrapContentHeight(),
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${talk.session.time.substringBefore(' ')} · ${talk.session.room}",
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                    )
                }
            }
            val tag = program.sessions[index].tag
            val isSaved = tag in saved
            val color by animateColorAsState(if (isSaved) palette.accentSoft else palette.accent)
            Box(
                Modifier.padding(top = 10.dp).width(124.dp).height(44.dp).clip(CircleShape)
                    .background(color)
                    .clickable(role = Role.Button) { saved = if (isSaved) saved - tag else saved + tag }
                    .testTag("save_session"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(if (isSaved) Res.string.watch_saved else Res.string.watch_save),
                    color = palette.onAccent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
