package org.jetbrains.kotlinconf.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.kotlinconf.model.Session
import org.jetbrains.kotlinconf.model.Speaker
import sample_kotlinconf.shared.generated.resources.Res
import sample_kotlinconf.shared.generated.resources.prog_s1_desc
import sample_kotlinconf.shared.generated.resources.prog_s1_room
import sample_kotlinconf.shared.generated.resources.prog_s1_time
import sample_kotlinconf.shared.generated.resources.prog_s1_title
import sample_kotlinconf.shared.generated.resources.prog_s2_desc
import sample_kotlinconf.shared.generated.resources.prog_s2_room
import sample_kotlinconf.shared.generated.resources.prog_s2_time
import sample_kotlinconf.shared.generated.resources.prog_s2_title
import sample_kotlinconf.shared.generated.resources.prog_s3_desc
import sample_kotlinconf.shared.generated.resources.prog_s3_room
import sample_kotlinconf.shared.generated.resources.prog_s3_time
import sample_kotlinconf.shared.generated.resources.prog_s3_title
import sample_kotlinconf.shared.generated.resources.prog_s4_desc
import sample_kotlinconf.shared.generated.resources.prog_s4_room
import sample_kotlinconf.shared.generated.resources.prog_s4_time
import sample_kotlinconf.shared.generated.resources.prog_s4_title
import sample_kotlinconf.shared.generated.resources.prog_s5_desc
import sample_kotlinconf.shared.generated.resources.prog_s5_room
import sample_kotlinconf.shared.generated.resources.prog_s5_time
import sample_kotlinconf.shared.generated.resources.prog_s5_title
import sample_kotlinconf.shared.generated.resources.prog_s6_desc
import sample_kotlinconf.shared.generated.resources.prog_s6_room
import sample_kotlinconf.shared.generated.resources.prog_s6_time
import sample_kotlinconf.shared.generated.resources.prog_s6_title
import sample_kotlinconf.shared.generated.resources.prog_s7_desc
import sample_kotlinconf.shared.generated.resources.prog_s7_room
import sample_kotlinconf.shared.generated.resources.prog_s7_time
import sample_kotlinconf.shared.generated.resources.prog_s7_title
import sample_kotlinconf.shared.generated.resources.prog_s8_desc
import sample_kotlinconf.shared.generated.resources.prog_s8_room
import sample_kotlinconf.shared.generated.resources.prog_s8_time
import sample_kotlinconf.shared.generated.resources.prog_s8_title
import sample_kotlinconf.shared.generated.resources.prog_sp1_bio
import sample_kotlinconf.shared.generated.resources.prog_sp1_company
import sample_kotlinconf.shared.generated.resources.prog_sp1_name
import sample_kotlinconf.shared.generated.resources.prog_sp1_role
import sample_kotlinconf.shared.generated.resources.prog_sp2_bio
import sample_kotlinconf.shared.generated.resources.prog_sp2_company
import sample_kotlinconf.shared.generated.resources.prog_sp2_name
import sample_kotlinconf.shared.generated.resources.prog_sp2_role
import sample_kotlinconf.shared.generated.resources.prog_sp3_bio
import sample_kotlinconf.shared.generated.resources.prog_sp3_company
import sample_kotlinconf.shared.generated.resources.prog_sp3_name
import sample_kotlinconf.shared.generated.resources.prog_sp3_role
import sample_kotlinconf.shared.generated.resources.prog_sp4_bio
import sample_kotlinconf.shared.generated.resources.prog_sp4_company
import sample_kotlinconf.shared.generated.resources.prog_sp4_name
import sample_kotlinconf.shared.generated.resources.prog_sp4_role
import sample_kotlinconf.shared.generated.resources.prog_sp5_bio
import sample_kotlinconf.shared.generated.resources.prog_sp5_company
import sample_kotlinconf.shared.generated.resources.prog_sp5_name
import sample_kotlinconf.shared.generated.resources.prog_sp5_role
import sample_kotlinconf.shared.generated.resources.prog_sp6_bio
import sample_kotlinconf.shared.generated.resources.prog_sp6_company
import sample_kotlinconf.shared.generated.resources.prog_sp6_name
import sample_kotlinconf.shared.generated.resources.prog_sp6_role
import sample_kotlinconf.shared.generated.resources.prog_track_backend
import sample_kotlinconf.shared.generated.resources.prog_track_keynote
import sample_kotlinconf.shared.generated.resources.prog_track_language
import sample_kotlinconf.shared.generated.resources.prog_track_tools
import sample_kotlinconf.shared.generated.resources.prog_track_ui

@Immutable
internal data class ProgramSession(
    val tag: String,
    val day: Int,
    val trackKey: String,
    val session: Session,
)

@Immutable
internal data class ConferenceProgram(
    val speakers: List<Pair<String, Speaker>>,
    val sessions: List<ProgramSession>,
)

/** The talks as the app shows them, in the language of the screen. */
@Composable
fun conferenceSessions(): List<Session> = loadConferenceProgram().sessions.map { it.session }

@Composable
internal fun loadConferenceProgram(): ConferenceProgram {
    val sp1 = Speaker(
        id = "speaker-1",
        name = stringResource(Res.string.prog_sp1_name),
        role = stringResource(Res.string.prog_sp1_role),
        company = stringResource(Res.string.prog_sp1_company),
        bio = stringResource(Res.string.prog_sp1_bio),
        initials = "NL",
    )
    val sp2 = Speaker(
        id = "speaker-2",
        name = stringResource(Res.string.prog_sp2_name),
        role = stringResource(Res.string.prog_sp2_role),
        company = stringResource(Res.string.prog_sp2_company),
        bio = stringResource(Res.string.prog_sp2_bio),
        initials = "MS",
    )
    val sp3 = Speaker(
        id = "speaker-3",
        name = stringResource(Res.string.prog_sp3_name),
        role = stringResource(Res.string.prog_sp3_role),
        company = stringResource(Res.string.prog_sp3_company),
        bio = stringResource(Res.string.prog_sp3_bio),
        initials = "PN",
    )
    val sp4 = Speaker(
        id = "speaker-4",
        name = stringResource(Res.string.prog_sp4_name),
        role = stringResource(Res.string.prog_sp4_role),
        company = stringResource(Res.string.prog_sp4_company),
        bio = stringResource(Res.string.prog_sp4_bio),
        initials = "TK",
    )
    val sp5 = Speaker(
        id = "speaker-5",
        name = stringResource(Res.string.prog_sp5_name),
        role = stringResource(Res.string.prog_sp5_role),
        company = stringResource(Res.string.prog_sp5_company),
        bio = stringResource(Res.string.prog_sp5_bio),
        initials = "MZ",
    )
    val sp6 = Speaker(
        id = "speaker-6",
        name = stringResource(Res.string.prog_sp6_name),
        role = stringResource(Res.string.prog_sp6_role),
        company = stringResource(Res.string.prog_sp6_company),
        bio = stringResource(Res.string.prog_sp6_bio),
        initials = "DO",
    )

    val tKeynote = stringResource(Res.string.prog_track_keynote)
    val tUi = stringResource(Res.string.prog_track_ui)
    val tLang = stringResource(Res.string.prog_track_language)
    val tBackend = stringResource(Res.string.prog_track_backend)
    val tTools = stringResource(Res.string.prog_track_tools)

    val sessions = listOf(
        ProgramSession(
            "session_1", 1, "keynote",
            Session(
                "session_1", stringResource(Res.string.prog_s1_title), sp1,
                stringResource(Res.string.prog_s1_time), stringResource(Res.string.prog_s1_room),
                tKeynote, stringResource(Res.string.prog_s1_desc), isKeynote = true,
            ),
        ),
        ProgramSession(
            "session_2", 1, "ui",
            Session(
                "session_2", stringResource(Res.string.prog_s2_title), sp4,
                stringResource(Res.string.prog_s2_time), stringResource(Res.string.prog_s2_room),
                tUi, stringResource(Res.string.prog_s2_desc),
            ),
        ),
        ProgramSession(
            "session_3", 1, "language",
            Session(
                "session_3", stringResource(Res.string.prog_s3_title), sp2,
                stringResource(Res.string.prog_s3_time), stringResource(Res.string.prog_s3_room),
                tLang, stringResource(Res.string.prog_s3_desc),
            ),
        ),
        ProgramSession(
            "session_4", 1, "backend",
            Session(
                "session_4", stringResource(Res.string.prog_s4_title), sp3,
                stringResource(Res.string.prog_s4_time), stringResource(Res.string.prog_s4_room),
                tBackend, stringResource(Res.string.prog_s4_desc),
            ),
        ),
        ProgramSession(
            "session_5", 2, "keynote",
            Session(
                "session_5", stringResource(Res.string.prog_s5_title), sp5,
                stringResource(Res.string.prog_s5_time), stringResource(Res.string.prog_s5_room),
                tKeynote, stringResource(Res.string.prog_s5_desc), isKeynote = true,
            ),
        ),
        ProgramSession(
            "session_6", 2, "ui",
            Session(
                "session_6", stringResource(Res.string.prog_s6_title), sp6,
                stringResource(Res.string.prog_s6_time), stringResource(Res.string.prog_s6_room),
                tUi, stringResource(Res.string.prog_s6_desc),
            ),
        ),
        ProgramSession(
            "session_7", 2, "tools",
            Session(
                "session_7", stringResource(Res.string.prog_s7_title), sp5,
                stringResource(Res.string.prog_s7_time), stringResource(Res.string.prog_s7_room),
                tTools, stringResource(Res.string.prog_s7_desc),
            ),
        ),
        ProgramSession(
            "session_8", 2, "language",
            Session(
                "session_8", stringResource(Res.string.prog_s8_title), sp4,
                stringResource(Res.string.prog_s8_time), stringResource(Res.string.prog_s8_room),
                tLang, stringResource(Res.string.prog_s8_desc),
            ),
        ),
    )

    return ConferenceProgram(
        speakers = listOf(
            "speaker_1" to sp1,
            "speaker_2" to sp2,
            "speaker_3" to sp3,
            "speaker_4" to sp4,
            "speaker_5" to sp5,
            "speaker_6" to sp6,
        ),
        sessions = sessions,
    )
}
