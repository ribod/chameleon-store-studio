package org.jetbrains.kotlinconf

import dev.ribod.storestudio.videos.ClipScreen
import dev.ribod.storestudio.videos.ClipScript
import dev.ribod.storestudio.videos.StoreVideoClip

// Animated pictures without background, to put over the videos

private const val DPI = 320
private const val SIDE = 400
private const val PIXELS = 1000

@StoreVideoClip("chart", locales = ["en-US"], screen = ClipScreen(SIDE, SIDE, DPI, PIXELS, transparent = true))
fun ClipScript.chart() {
    content { ChartArt() }
    hold(5.0)
}

@StoreVideoClip("globe", locales = ["en-US"], screen = ClipScreen(SIDE, SIDE, DPI, PIXELS, transparent = true))
fun ClipScript.globe() {
    content { GlobeArt() }
    hold(6.0)
}

@StoreVideoClip("bookmark", locales = ["en-US"], screen = ClipScreen(SIDE, SIDE, DPI, PIXELS, transparent = true))
fun ClipScript.bookmark() {
    content { BookmarkArt() }
    hold(5.0)
}

/** The one with words, so there is one for each language. */
@StoreVideoClip("cards", screen = ClipScreen(SIDE, SIDE, DPI, PIXELS, transparent = true))
fun ClipScript.cards() {
    content { CardsArt() }
    hold(5.0)
}
