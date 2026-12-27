# Limits & Troubleshooting

## Limits

- **Composables run only while recording**, not in the browser: after changing one, record its clip again.
- **What belongs to the system is not drawn** in a clip: keyboard, maps, web pages, camera and permission dialogs. Use
  a [recording of your own](clips.md#your-own-recording) for those parts.
- **Ten minutes** and 4096 pixels a side, at most.
- **Pictures are not identical between computers.** On a Mac, exporting uses the graphics card. `frame`, `sheet`,
  `approve` and `verify` always draw with the processor. `STORESTUDIO_GPU=no` makes exports do it too.
- **Not tried yet:** Windows, recording clips on Linux, and opening the layers in every editor.

## Recording

??? question "There are no functions with @StoreVideoClip"
    They go in `src/videos/kotlin` of the module that has the plugin, as top-level functions that are not private:
    `@StoreVideoClip("id") fun ClipScript.name() { … }`. In a project with flavors, check also that `videos.testTask` is
    the unit test task of the variant you want.

??? question "@StoreVideoClip is not found by the compiler"
    The plugin adds the library when the folder `src/videos` exists: sync the project after creating it. With
    `autoDependencies.set(false)`, add it yourself:
    `testImplementation("dev.ribod.storestudio:store-studio-videos:<version>")`.

??? question "My Application class starts things that do not work here"
    A clip starts the `Application` of your app, like a phone does. To use an empty one only for the clips, write
    `application=android.app.Application` in
    `src/test/resources/dev/ribod/storestudio/videos/robolectric.properties`.

??? question "Waited 15 s for a tag to appear"
    The message has the tags that were on screen and the path of a picture, `<clip>-stuck.png`. The tag may be another
    one, or the screen waits for the network or for a clock that is not the one of Compose.

??? question "The text is in the wrong language"
    A clip uses the resources of the language as it is written in `storeStudio { locales { } }`. Register the tag your
    resources have, and give the one of each store there: `register("es-MX") { playStore.set("es-419") }`.

??? question "A device looks stretched or empty"
    It is what your app shows at that size. Give watches, TV and cars their own content.

## Editing

??? question "The clip on screen has no zone with that name"
    A zone is a `testTag` that is visible at that second of the clip. Use **Pick** in the editor to see which ones there
    are.

??? question "There is no font to write it"
    Set `font` in the video: a file of `assets/` or a font of the app. System fonts are not used, so that the video is the
    same on every computer.

??? question "The preview shows an old screen"
    Record it again with `storeVideoClips`. The page updates on its own.

??? question "The page says it cannot open, or asks for a key"
    The address changes each time the task starts. Use the last one it printed.

??? question "There is no sound"
    Browsers don't play sound until you click the page.

## Exporting

??? question "Out of memory"
    Raise `videos.maxHeapSize`, or draw fewer parts at once with `chameleon video render promo --workers 1`.

??? question "ffmpeg does not start on Linux"
    Install the one of the system and set `STORESTUDIO_FFMPEG`. See [Linux](ci.md#linux).

??? question "libGL, libEGL or fontconfig is missing"
    Skia needs them even without a screen. See [Linux](ci.md#linux).

??? question "The upload was rejected"
    Export with `--for` and the name of the place: it adjusts size, rate and quality.
