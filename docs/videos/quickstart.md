# Your First Video

This page goes from a project that already uses the plugin to a video of 6 seconds with your app inside
a phone. If you don't have the plugin yet, start with [Installation](../installation.md).

## 1. Prepare the module

Devices, stores and languages are inherited from `storeStudio { }`: videos use the same `defaultDevices`,
`targets` and `locales` as screenshots (or `en-US` when no locales are configured). If you have none yet:

```kotlin title="app/build.gradle.kts"
storeStudio {
    locales {
        register("en-US")
        register("es-MX")
    }
}
```

[Configuration](#configuration) explains when you need the `videos { }` block, such as choosing different
device families only for videos.

## 2. Write a clip

A clip is a function that says what happens on screen. Create the folder `src/videos/kotlin` in the module and
write it there: the plugin adds what it needs, and nothing in that folder travels inside your app. Elements are found
by their `testTag`.

```kotlin title="app/src/videos/kotlin/com/example/Clips.kt"
import dev.ribod.storestudio.videos.ClipScript
import dev.ribod.storestudio.videos.StoreVideoClip

@StoreVideoClip("checkout")
fun ClipScript.checkout() {
    content { AppTheme { CheckoutScreen(sampleCart) } }
    waitFor("pay")
    hold(2.0)
    mark("tap")
    tap("pay")
    waitFor("receipt")
    hold(3.0)
}
```

Sync the project in the IDE after creating the folder, and then record it:

```bash
./gradlew :app:storeVideoClips
```

This writes `videos/clips/checkout-phone-en-US.mov`, one for each device and language, and next to each one a
`.clip.json` with the marks and the place of every `testTag`.

## 3. Create the video

```bash
./gradlew :app:storeVideoCreate --video=promo
```

The empty video is `app/videos/promo.video.json`. Texts need a font file: put one in
`videos/assets/`, for example [Inter](https://rsms.me/inter/), or use one of your app with
`"font": "@font/inter"`. Then write this:

```json title="app/videos/promo.video.json"
{
  "schemaVersion": 1,
  "id": "promo",
  "size": "1080x1920",
  "duration": 6,
  "locales": ["en-US", "es-MX"],
  "font": "assets/inter.ttf",
  "device": "phone",
  "clips": { "app": { "src": "clips/checkout-{device}-{locale}.mov" } },
  "tracks": [
    { "id": "back", "type": "media", "items": [
      { "id": "sky", "start": 0, "end": 6, "colors": ["#3A1C8C", "#B14BE0"], "motion": "folds" }
    ] },
    { "id": "phone", "type": "device", "fit": 0.72, "statusBar": {},
      "items": [{ "id": "walk", "start": 0, "end": 6, "clip": "app" }],
      "camera": [
        { "id": "rest", "at": 0, "size": 1, "x": 0.5, "y": 0.6 },
        { "id": "near", "at": 1.2, "size": 1.3, "y": 0.6, "focus": "pay" },
        { "id": "back-out", "at": 3, "size": 1, "focus": [0, 0, 1, 1] }
      ] },
    { "id": "taps", "type": "tap", "items": [
      { "id": "tap-pay", "start": 1.4, "end": 2.1, "zone": "pay" }
    ] },
    { "id": "words", "type": "text", "items": [
      { "id": "title", "start": 0, "end": 6, "text": { "en-US": "Pay in one tap", "es-MX": "Paga con un toque" } }
    ] }
  ]
}
```

Tracks paint in order: the first one is at the back.

## 4. Look at it and change it

```bash
./gradlew :app:storeVideoPreview --video=promo
```

The task prints an address like `http://127.0.0.1:52018/?key=…&video=promo`. Open it in your browser.
What you change there is saved in the JSON, and what you change in the JSON appears there. Stop it with
++ctrl+c++. [The Editor](editor.md) explains the page.

## 5. Export it

```bash
./gradlew :app:storeVideoCheck --video=promo    # mistakes, without exporting
./gradlew :app:storeVideoExport --video=promo   # one MP4 for each language
```

The videos are in `app/build/store/videos/`. Exporting records the clips again first if the app changed.

## 6. Approve it

```bash
./gradlew :app:storeVideoApprove
```

Commit `app/videos/` and `app/.store/videos.json`. From now on `storeVideoVerify` fails when a change in the
app or in the file changes the video. See [Review & CI](ci.md).

## Configuration

Everything is optional. Videos inherit `defaultDevices`, `targets` and `locales` from `storeStudio { }`
(falling back to `en-US` when no locales are configured); set `devices` only when videos use different
device families:

```kotlin title="app/build.gradle.kts"
import dev.ribod.storestudio.annotations.DeviceFamily

storeStudio {
    videos {
        directory.set(layout.projectDirectory.dir("videos"))
        devices.set(setOf(DeviceFamily.PHONE, DeviceFamily.TABLET, DeviceFamily.WATCH))
        maxHeapSize.set("2g")
    }
}
```

| Option | Default | What it is |
|---|---|---|
| `directory` | `videos` | Folder with the `*.video.json` files. `.store/` and `build/store/videos/` go next to it: a folder outside the module takes them there. |
| `devices` | `defaultDevices` | `Set<DeviceFamily>` the clips are recorded on, combined with `targets`. `PHONE` is `phone` for Google Play and `iphone` for the App Store; `TABLET` is `tablet` and `ipad`; `TABLET_7` is `tablet-7`, `DESKTOP` is `laptop`, `WATCH` is `watch`, `TV` is `tv`, `AUTO` is `car` and `XR` is `xr`. Only needed when videos use other families than `defaultDevices`. |
| `testTask` | the unit tests of `variant` | Unit test task the clips are compiled with. With the Android plugin for Kotlin Multiplatform libraries, `testAndroidHostTest`. |
| `maxHeapSize` | `2g` | Memory of the programs that record and draw. |
