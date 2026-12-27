package dev.ribod.storestudio.video.model

internal fun Checker.notes(track: NotesTrack) {
    if (track.tempo !in 20.0..400.0) error(track.id, "tempo must be between 20 and 400")
    if (track.volume !in 0.0..2.0) error(track.id, "volume must be between 0 and 2")
    if (track.pan !in -1.0..1.0) error(track.id, "pan must be between -1 and 1")
    if (track.reverb !in 0.0..1.0) error(track.id, "reverb must be between 0 and 1")
    val drums = track.instrument == Instrument.DRUMS
    track.items.forEach { item ->
        val loop = item.loop
        if (loop != null && !(loop >= MIN_LOOP)) {
            error(item.id, if (loop <= 0) "loop must be more than 0" else "loop is too short")
        }
        if (drums && item.transpose != 0) warn(item.id, "drums are not transposed")
        // Half a millisecond of slack: seconds written by hand or by an import are rounded
        val beats = (item.end - item.start + 0.0005) * track.tempo / 60
        item.notes.forEach { text ->
            val note = try {
                Note.parse(text, drums)
            } catch (e: IllegalArgumentException) {
                return@forEach error(item.id, "note \"$text\": ${e.message}")
            }
            if (!drums && note.pitch + item.transpose !in 0..127) {
                error(item.id, "note \"$text\": transposed out of range")
            }
            // With a loop, cutting the last turn is what is wanted
            val last = if (loop == null) note.beat + note.length else note.beat
            if (if (loop == null) last > beats else last >= beats) {
                warn(item.id, "note \"$text\" goes past the end of the item")
            }
        }
    }
}
