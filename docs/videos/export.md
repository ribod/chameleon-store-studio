# Shapes, Platforms & Export

## One file, every shape

A vertical video for TikTok and a wide one for YouTube are the same video with other sizes. `formats` keeps only
what changes, by the `id` of the element:

```json
"formats": {
  "wide": {
    "size": "1920x1080",
    "device": "laptop",
    "changes": {
      "title": { "size": 0.05, "x": 0.25 },
      "near": { "size": 1.1 },
      "confetti": null
    }
  }
}
```

| Field | |
|---|---|
| `size`, `fps`, `duration` | When they are others. |
| `device` | Uses the clips of that device, for names with `{device}`. |
| `changes` | Fields for a track, element or camera key. `null` takes away a field, or the whole element. |

In the editor, choose the format and change what you need. By commands:

```bash
chameleon video format promo --name wide --size 1920x1080 --device laptop
chameleon video set promo --id title --format wide --values '{"size": 0.05}'
```

`./gradlew :app:storeVideoSync` adds to your videos the languages and devices that the project has and they don't: one
format for each new device.

## Export

```bash
./gradlew :app:storeVideoExport                                   # every video, in every language
./gradlew :app:storeVideoExport --video=promo --locale=es-MX      # only one
./gradlew :app:storeVideoExport --video=promo --format=wide       # one of its shapes
./gradlew :app:storeVideoExport --video=promo --format=all        # all of them
./gradlew :app:storeVideoExport --video=promo --for=tiktok        # with the rules of a place
```

The files are `build/store/videos/<video>[-<format>][-<platform>]-<locale>.mp4`, in H.264 and AAC, with an `.srt` when
there are subtitles.

The task first records the clips if the app changed. To export with the ones you have, add `-x storeVideoClips`.

## Platforms

`--for` chooses the shape that fits, limits the frames per second, sets the quality and checks the length and the
weight:

| Name | Sizes | Length | Frames per second |
|---|---|---|---|
| `youtube` | 1920×1080, 2560×1440, 3840×2160 | up to 12 hours | 60 |
| `youtube-shorts` | 1080×1920, 1080×1080 | up to 3 minutes | 60 |
| `tiktok` | 1080×1920, 1080×1080, 1920×1080 | up to 10 minutes, 500 MB | 60 |
| `play-store` | 1920×1080, 1080×1920 | first 30 s play on their own, muted | 60 |
| `app-store-iphone` | 886×1920, 1920×886 | 15 to 30 s, 500 MB | 30 |
| `app-store-ipad` | 1200×1600, 1600×1200 | 15 to 30 s, 500 MB | 30 |
| `app-store-mac` | 1920×1080 | 15 to 30 s, 500 MB | 30 |

- `chameleon video platforms` prints them with the page each rule comes from. The places change them: look there
  before a launch.
- `storeVideoCheck --for=tiktok` also warns about texts that the buttons of the place may cover.
- Videos themselves last up to 10 minutes, whatever the place allows.
- App previews of the App Store may only show the app itself: leave art, hands and devices out of them, with
  `"frame": "none"`. See [Apple's guidelines](https://developer.apple.com/app-store/app-previews/).
- Google Play takes a YouTube link, not a file. Upload it there without ads.

Exporting does not publish anything.

## Finish it in another editor

```bash
chameleon video render promo --locale en-US --layers yes
```

Next to the MP4 there is a folder with one file for each track, with a transparent background (ProRes 4444), and each
sound as WAV. They all start at zero and last the same: put one over another, in the order of their numbers, in
CapCut, DaVinci Resolve, Premiere or Final Cut. With `--from` and `--to` they are only that part.

They are large, about 1 GB for each moving background of 24 seconds, and what you change there does not come back to
the JSON.

## Take it to another project

```bash
chameleon video pack promo                       # build/store/videos/promo.video.zip
chameleon video unpack --file promo.video.zip    # in the other project
```

The pack has the JSON, fonts, pictures, sounds, texts already translated and clips as they were recorded. Composables
are code of your app and stay in it: to change those screens, record new clips with the same names.

## How long it takes

Exporting one language, measured with the videos of the sample:

| Video | M3 Mac | Linux, 2 cores |
|---|---|---|
| Phone, 10 s, 1080×1920 at 60 fps | 8 s | 1 min |
| Tutorial with subtitles, 22 s, 1920×1080 | 9 s | 50 s |
| Eight devices and every effect, 24 s | 20 s | 2 min 20 s |

It takes 1 to 2 GB of memory. To know the time of your video on a computer:

```bash
chameleon video benchmark promo --seconds 6
```

What makes it slower, from most to least: a `shader` over the whole canvas outside a Mac, several devices at once,
large blurred areas, and 60 frames per second in place of 30.

While you work, export less: `chameleon video render promo --locale en-US --from 3 --to 6 --width 540`.
