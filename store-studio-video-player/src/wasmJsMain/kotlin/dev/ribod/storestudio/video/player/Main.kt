@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.ribod.storestudio.video.player

import org.jetbrains.skiko.wasm.onWasmReady
import org.khronos.webgl.Int8Array
import org.khronos.webgl.get

private fun bytes(array: Int8Array) = ByteArray(array.length) { array[it] }

internal fun onDraw(second: Double): Unit =
    js("window.chameleonPlayer.onDraw && window.chameleonPlayer.onDraw(second)")

private fun install(
    mount: (String) -> Unit,
    load: (String, String) -> String,
    addVideo: (String, String) -> String,
    seek: (Double) -> Unit,
    prepare: (Double) -> Unit,
    needs: (Double) -> String,
    zones: (Double) -> String,
    addImage: (String, Int8Array) -> Unit,
    addFont: (String, Int8Array) -> Unit,
    addFrame: (String, Int, Int, Double, Int8Array) -> Unit,
    addShape: (String, Double) -> Unit,
    addChanges: (String, Int, String) -> Unit,
    hasRoom: () -> Boolean,
    forget: (String) -> Unit,
): Unit = js(
    """{
    window.chameleonPlayer = { mount, load, addVideo, seek, prepare, needs, zones, addImage, addFont, addFrame, addShape, addChanges, hasRoom, forget };
    window.dispatchEvent(new Event('chameleon-player'));
    }""",
)

// The page may send pictures at once, and decoding them needs Skia
fun main() = onWasmReady {
    val player = Player()
    install(
        mount = player::mount,
        load = player::load,
        addVideo = player::addVideo,
        seek = player::seek,
        prepare = player::prepare,
        needs = player::needs,
        zones = player::zones,
        addImage = { path, data -> player.addImage(path, bytes(data)) },
        addFont = { path, data -> player.addFont(path, bytes(data)) },
        addFrame = { path, width, step, second, data ->
            player.addFrame(path, width, step, second, bytes(data))
        },
        addShape = player::addShape,
        addChanges = player::addChanges,
        hasRoom = player::hasRoom,
        forget = player::forget,
    )
}
