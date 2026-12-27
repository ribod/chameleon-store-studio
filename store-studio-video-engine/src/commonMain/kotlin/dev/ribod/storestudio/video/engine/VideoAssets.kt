package dev.ribod.storestudio.video.engine

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontFamily
import dev.ribod.storestudio.video.model.VideoProject

/**
 * The files of a video, already loaded. A null means the file is not there (yet): that piece is
 * left out and the rest of the frame is still drawn.
 */
public interface VideoAssets {
    public fun image(path: String): ImageBitmap?

    /** What the clip in [path] shows at [second]: its last frame at or before that time. */
    public fun clip(path: String, second: Double): ImageBitmap?

    /** Another video used as a clip. */
    public fun video(path: String): VideoProject? = null

    public fun font(path: String, weight: Int): FontFamily?
}
