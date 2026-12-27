package dev.ribod.storestudio.video.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Music written with notes, like a MIDI file, and played by the instruments of Chameleon. */
@Serializable
@SerialName("notes")
public data class NotesTrack(
    override val id: String,
    override val items: List<NotesItem>,
    /** Beats per minute. */
    val tempo: Double = 120.0,
    val volume: Double = 1.0,
    /** Left -1, right 1. */
    val pan: Double = 0.0,
    /** From 0, dry, to 1. */
    val reverb: Double = 0.15,
    val instrument: Instrument = Instrument.PIANO,
) : Track

/** A phrase. Its notes start counting beats at [start]. */
@Serializable
public data class NotesItem(
    override val id: String,
    override val start: Double,
    override val end: Double,
    /** One note each: `"beat pitch length velocity"`, for example `"0 G4 1 0.8"`. */
    val notes: List<String>,
    /** Repeats the notes every so many beats until [end]. */
    val loop: Double? = null,
    /** Semitones up or down. */
    val transpose: Int = 0,
) : TimedItem

@Serializable
public enum class Instrument {
    @SerialName("piano")
    PIANO,

    @SerialName("mandolin")
    MANDOLIN,

    @SerialName("bass")
    BASS,

    @SerialName("brass")
    BRASS,

    @SerialName("strings")
    STRINGS,

    @SerialName("pad")
    PAD,

    @SerialName("bell")
    BELL,

    @SerialName("lead")
    LEAD,

    /** Its pitches are `kick`, `snare`, `clap`, `hat`, `open-hat`, `shaker`, `tom` and `crash`. */
    @SerialName("drums")
    DRUMS,
}
