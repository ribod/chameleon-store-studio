# Videos

Chameleon makes videos of your app the way it makes screenshots: from your composables, on every
device and in every language, with files that live in Git. A promo for the store, a tutorial with
subtitles or a wide video for YouTube are the same kind of file.

!!! warning "Experimental"
    The file format, the tasks and the commands may still change between versions.

![Six moments of a promotional video](../assets/img/video/sheet.jpg)

## How it works

```mermaid
flowchart LR
    CODE["Your composables"] -->|"storeVideoClips<br/>Robolectric"| CLIPS["clips/*.mov<br/>+ where each element was"]
    OWN["Your own recording"] -->|"import"| ASSETS["assets/"]
    CLIPS --> JSON["promo.video.json"]
    ASSETS --> JSON
    EDIT["Editor · commands · AI agents<br/>text editor"] <--> JSON
    JSON -->|"storeVideoExport"| MP4["build/store/videos/<br/>promo-en-US.mp4"]
```

There are two steps, and they are independent:

1. **Record the app.** A *clip* is a function that uses your app. It runs on the JVM, without an emulator,
   and writes a recording plus the place of every element in every frame.
2. **Make the video.** A *video* is a JSON file with tracks: background, device, texts, music. It is
   the only source of truth. The editor in the browser and the exported MP4 draw it with the same engine,
   written in Compose.

You can skip the first step and use a recording made on a phone, or mix both.

## What goes in Git

| Path | In Git | What it is |
|---|---|---|
| `videos/*.video.json` | Yes | The videos |
| `videos/assets/` | Yes | Fonts, pictures, sounds and recordings of your own |
| `.store/videos.json` | Yes | How the approved videos look and what they say |
| `videos/clips/` | No | Recorded from composables; ignored on its own |
| `build/store/videos/` | No | Exported videos and temporary files |

## What you can make

| | |
|---|---|
| **Promos** | Devices that move in 3D, taps, elements that rise from the screen, animated titles, music |
| **Tutorials** | The screen alone, zoom on what matters, subtitles and music |
| **Store previews** | The sizes, lengths and rates that App Store Connect and Google Play ask for |
| **Every device** | Phone, iPhone, tablets, iPad, laptop, watches, TV, car and XR, from one file |
| **Pure animation** | Titles, moving backgrounds, logos and charts, without showing the app |

![The same video on eleven devices](../assets/img/video/devices.jpg)

## Where to go next

- [Your First Video](quickstart.md): from an empty project to an MP4.
- [Recording the App](clips.md): everything a clip can do.
- [The Editor](editor.md): the page, its keys and the browsers it works in.
- [Video File](file.md): every track and field.
- [Music, Sound & Subtitles](sound.md)
- [Shapes, Platforms & Export](export.md)
- [Review & CI](ci.md)
- [Commands & AI Agents](commands.md)
- [Limits & Troubleshooting](troubleshooting.md)

The sample in `samples/sample-kotlinconf/videos` has four complete videos: `every-device` (eleven
devices), `guide` (a tutorial with subtitles), `limits` (everything at once) and `devsummit` (a promo).
