# Recording the App

A clip is what the app shows inside a video. There are two ways to get one, and a video can mix them:

| | From composables | Your own recording |
|---|---|---|
| How | A function | A phone, an emulator, any video file |
| When the app changes | It is recorded again on its own | You record it again |
| Devices and languages | All of them with one function | One recording for each |
| Zoom to an element | By its `testTag`, even if it moves | To an area you name |
| Keyboard, maps, camera | Not drawn | As in real life |

## From composables

A clip is a top-level function in `src/videos/kotlin`, with `@StoreVideoClip` and `ClipScript` before its name:

```kotlin
@StoreVideoClip("checkout", dark = true)
fun ClipScript.checkout() {
    content { App() }
    waitFor("pay")
    hold(2.0)
}
```

It draws one frame at a time: time only moves when the script says so. A slow computer records the same clip as a
fast one, and it never stutters. It is the real Android code of your app, with its resources, running on your computer
with [Robolectric](https://robolectric.org) inside; no emulator, and no tests to write.

What the annotation can say:

| Option | Default | |
|---|---|---|
| `id` | required | Name of the clip |
| `devices` | all | Only these `DeviceFamily` values, of the devices of the project |
| `targets` | all | Only these `StoreTarget` values, of the devices of the project |
| `locales` | all | Only these, of the languages of the project |
| `dark` | `false` | Dark theme |
| `screen` | the one of the device | See [Other screens](#other-screens) |

And what the script can do:

| Function | What it does |
|---|---|
| `content { App() }` | Shows a composable. Always the first line. |
| `hold(seconds)` | Records without touching anything. |
| `waitFor(tag)` | Records until an element appears. Fails after 15 seconds of the clip, with a picture of where it got stuck and the tags on screen. |
| `waitUntilGone(tag)` | Records until an element goes. |
| `tap(tag)` | Taps an element. |
| `scrollTo(tag)` | Drags the list like a finger until the element is on screen. |
| `exists(tag)` | Whether an element is there, for scripts that change with the device. |
| `mark(name)` | Names this instant, so a video can start from it. |
| `follow(name, tags…)` | Names the area that holds several elements, with `paddingDp` around them. It also takes matchers, for elements without a tag: `follow("total", hasText("Total"))`. |
| `device`, `locale` | What is being recorded, for scripts that change with it. |
| `compose` | The finders of Compose, for any other gesture: `compose.onNodeWithText("Total").performTouchInput { longClick() }`. |
| `elapsedMillis` | Time recorded so far, for an app with its own clock. |

A tag can be a regular expression: `waitFor("item_.*")`. Every `testTag` on screen is saved with its place
in each frame; `follow` is only for areas without one.

!!! tip "Give people time"
    The length of a clip is decided here. For a tutorial, write the `hold` of each step as long as its
    explanation takes, and use `speed` in the video for small corrections.

### Devices

A clip is recorded on every device (from `defaultDevices` or `videos.devices`, combined with `targets`)
and in every language of `storeStudio { }`. The file name is `<id>-<device>-<locale>.mov`, and a video
finds it with `"clips/<id>-{device}-{locale}.mov"`.

Use `devices` (`DeviceFamily`) and `targets` (`StoreTarget`) on `@StoreVideoClip` to narrow which of
the project's devices a clip runs on, just like `@StoreScreenshot`. Families without an App Store
equivalent (`TABLET_7`, `DESKTOP`, `WATCH`, `TV`, `AUTO`, `XR`) are kept whatever `targets` says.

| Device | Family | Screen in dp | Width of the clip | The system tells the app |
|---|---|---|---|---|
| `phone` | `PHONE` (Play) | 411 × 914 | 1440 px | Phone |
| `iphone` | `PHONE` (App Store) | 440 × 956 | 1440 px | Phone, with the space of the Dynamic Island |
| `tablet-7` | `TABLET_7` | 600 × 960 | 1440 px | Tablet |
| `tablet` | `TABLET` (Play) | 1280 × 800 | 1920 px | Tablet, lying down |
| `ipad` | `TABLET` (App Store) | 1024 × 1366 | 1536 px | Tablet |
| `laptop` | `DESKTOP` | 1280 × 800 | 1920 px | Desk |
| `watch` | `WATCH` | 227 × 227, round | 908 px | Watch |
| `tv` | `TV` | 960 × 540 | 1920 px | Television |
| `car` | `AUTO` | 1024 × 600 | 1920 px | Car |
| `xr` | `XR` | 1024 × 640 | 1920 px | Headset |

For a square watch, use [`ClipScreen`](#other-screens).

It is always Compose on Android that draws. An app that looks different on iOS or on a desktop has to be
told which one it is, with `device` (`ClipDevice`). And a screen that was not made for a watch looks as
bad in a video as in real life: give each kind of device its own content.

```kotlin
@StoreVideoClip("plan")
fun ClipScript.plan() {
    content { if (device == ClipDevice.WATCH) WatchApp() else App() }
    waitFor("session")
    hold(3.0)
}
```

### Other screens

`screen` changes only what you say. With a width and a height it is a size of your own, recorded once for each
language in `<id>-<locale>.mov`:

```kotlin
@StoreVideoClip("wide", screen = ClipScreen(widthDp = 840, heightDp = 600, pixels = 1680))
fun ClipScript.wide() { … }
```

| Field | Default | |
|---|---|---|
| `widthDp`, `heightDp`, `dpi` | the ones of the device | What the app believes the screen is |
| `pixels` | the ones of the device | Width of the clip. Larger is sharper when you zoom, and slower |
| `fps` | 60 | |
| `statusBarDp`, `navigationBarDp` | the ones of the device | Space the app leaves for the bars of the system. They are not drawn: the video draws a clean status bar |
| `transparent` | `false` | No background, see below |

### Drawings and animations

Anything made with Compose can be a clip: a chart that grows, a logo, a card that turns. With a transparent
screen it goes over the rest of the video:

```kotlin
@StoreVideoClip(
    "chart",
    locales = ["en-US"],
    screen = ClipScreen(400, 400, dpi = 320, pixels = 1000, transparent = true),
)
fun ClipScript.chart() {
    content { SalesChart() }
    hold(4.0)
}
```

Use it in a `media` track with a `box`. Animations must move with the clock of Compose (`animate*AsState`,
`withFrameNanos`), not with the clock of the computer.

### Start on any screen

A clip does not have to walk through the app to reach a screen. With [Navigation 3](https://developer.android.com/guide/navigation/navigation-3)
the back stack is a list, so open the app with the screens you want already in it. Going back works too, because the
ones before are there:

```kotlin
@StoreVideoClip("receipt")
fun ClipScript.receipt() {
    content { App(backStack = remember { mutableStateListOf(Home, Cart, Receipt(id = 7)) }) }
    hold(3.0)
}
```

Your app only needs to receive the back stack as a parameter, with the usual one as default. View models, dialogs and
transitions work as in the app.

### Use sample data

Give the app its dependencies as in any other place. With [Metro](https://zacsweers.github.io/metro/), let your app ask
for a normal interface and make a graph for the clips in the same folder, with sample data in place of the network:

```kotlin title="app/src/main/kotlin/com/example/AppParts.kt"
interface AppParts { val orders: OrderRepository }

@DependencyGraph
interface AppGraph : AppParts { … }
```

```kotlin title="app/src/videos/kotlin/com/example/ClipGraph.kt"
@DependencyGraph
interface ClipGraph : AppParts {
    @Provides fun orders(): OrderRepository = SampleOrders()
}

@StoreVideoClip("orders")
fun ClipScript.orders() {
    val parts = createGraph<ClipGraph>()
    content { App(parts) }
    waitFor("order_.*")
    hold(3.0)
}
```

The module needs the plugin of Metro. With another library, or with none, it is the same: pass the sample objects to
your composable.

### What works well

- Use sample data. A clip can run the whole app, with its database, but what comes from the network must
  be there without it.
- Hide anything random or tied to today's date: a clip should be the same each time.
- One function for each path. `./gradlew :app:storeVideoClips --clip=checkout --devices=phone` records only that one.
- Dialogs, bottom sheets and other windows are recorded with their shade.

## Your own recording

Put the video in the project with the [`chameleon` command](commands.md), which also makes it a clip:

```bash
chameleon video import promo --file ~/Downloads/maps.mp4 --clip maps
chameleon video import promo --file ~/Downloads/maps-es.mp4 --clip maps --locale es-MX
```

It is copied to `videos/assets/`. Name the seconds and the areas you want to use; areas are fractions of the
screen, from the top left:

```bash
chameleon video mark promo --clip maps --name open --second 2.4
chameleon video zone promo --clip maps --name search --x 0.05 --y 0.06 --width 0.9 --height 0.07
```

After that it works like any other clip. For a good result, record with a clean status bar, in the device
language of the video, and leave a second still at the beginning and the end. On Android:

```bash
adb shell screenrecord --bit-rate 20000000 /sdcard/maps.mp4
```

!!! note "Without a status bar of its own"
    A clip from composables leaves the space empty and the device track draws the bar. Your own recording
    already has one, so don't set `statusBar` for it.
