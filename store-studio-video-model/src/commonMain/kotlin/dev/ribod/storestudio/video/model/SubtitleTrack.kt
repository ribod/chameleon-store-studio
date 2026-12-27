package dev.ribod.storestudio.video.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Subtitles in the picture and, when it is exported, in a file next to the video. */
@Serializable
@SerialName("subtitles")
public data class SubtitleTrack(
    override val id: String,
    override val items: List<SubtitleItem> = emptyList(),
    /** Draws them in the picture. Without it they are only in the file. */
    val burn: Boolean = true,
    val font: Localized<String>? = null,
    /** Letter height, as a fraction of the shorter side of the canvas. */
    val size: Double = 0.045,
    val weight: Int = 600,
    val color: String = "#FFFFFF",
    /** Colour of the box behind the words. */
    val background: String? = "#B3000000",
    /** Bottom of the block, as a fraction of the height. */
    val y: Double = 0.94,
    /** Widest a line may be, as a fraction of the width. */
    val width: Double = 0.86,
) : Track

@Serializable
public data class SubtitleItem(
    override val id: String,
    override val start: Double,
    override val end: Double,
    val text: Localized<String>,
) : TimedItem
