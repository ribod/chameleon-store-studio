# Video File

A video is `videos/<name>.video.json`. The editor writes it for you, but it is made to be read, changed by
hand and reviewed in a pull request: short elements take one line and every element has an `id`, so Git
shows only what changed.

Seconds are always counted from the start of the video. Positions and sizes are fractions of the canvas,
so a video looks the same at any resolution.

## The video

```json
{
  "schemaVersion": 1,
  "id": "promo",
  "size": "1080x1920",
  "fps": 60,
  "duration": 15,
  "locales": ["en-US", "es-MX"],
  "font": "assets/inter.ttf",
  "device": "phone",
  "clips": {},
  "tracks": [],
  "formats": {}
}
```

| Field | Default | |
|---|---|---|
| `schemaVersion` | required | Always `1`. |
| `id` | required | Letters, numbers, `-` and `_`. The same as the file name. |
| `size` | required | Canvas in pixels. Even numbers, up to 4096. |
| `fps` | `60` | 1 to 120. |
| `duration` | required | Seconds, up to 600. |
| `locales` | required | The first one is used when a value is missing for another. |
| `font` | | Font file of the texts that don't choose their own. |
| `device` | `phone` in names | The device this video is for. It replaces `{device}` in the names of the clips. |
| `clips` | | The recordings it uses, by name. |
| `tracks` | | What is seen and heard. The first one is at the back. |
| `formats` | | The same video in other shapes. See [Shapes, Platforms & Export](export.md). |

Every `id` of the file is unique, tracks and camera keys included.

### Values for each language

Any text, file or font can be one value for everybody or one for each language:

```json
{ "id": "title", "start": 0, "end": 4, "text": { "en-US": "Pay in one tap", "es-MX": "Paga con un toque" } }
```

A language without a value takes, in this order: the same language of another region, and the first of
`locales`. `check` warns about it.

### Texts, colours and pictures of the app

A video can use the resources of your project by name, so it changes when they do and it is already
translated:

| | Android | Compose Multiplatform |
|---|---|---|
| Text | `@string/title` | `Res.string.title` |
| Plural | `@plurals/days` | `Res.plurals.days` |
| Picture (PNG, JPG, WebP, vector) | `@drawable/logo`, `@mipmap/ic_launcher` | `Res.drawable.logo` |
| Font | `@font/inter` | `Res.font.inter` |
| Colour | `@color/brand` | |

- With arguments: `"text": { "resource": "@plurals/days", "count": 3, "args": [3] }`. Without `args`, a plural uses
  `count`.
- If two modules have the same name, put the module in front: `":shared#Res.string.title"`.
- `chameleon video resources --find title` looks for them, and so do the **Media** and **Text** phases of the editor.
- Texts that only the video uses can live in the `debug` resources, so they don't travel in the app.
- Vector drawables are drawn as pictures. What depends on a theme, and gradients, are not supported.

### Clips

```json
{
  "clips": {
    "app": { "src": "clips/checkout-{device}-{locale}.mov" },
    "maps": { "src": "assets/maps.mp4", "marks": { "open": 2.4 }, "zones": { "search": [0.05, 0.06, 0.9, 0.07] } },
    "ending": { "src": "logo.video.json" }
  }
}
```

| Field | |
|---|---|
| `src` | The file. `{device}` and `{locale}` are replaced. It can be **another video** of the same folder, drawn again and not copied: one ending closes many videos. |
| `marks` | Names for seconds of the clip. |
| `zones` | Names for areas `[x, y, width, height]`, or a list of `[second, x, y, width, height]` for one that moves. |
| `device` | What it was recorded on, to choose the frame. |

A clip made from composables brings its marks, zones and device in the `.clip.json` next to it: you
don't write them here. If you do, yours win.

## Tracks

Every track has `id`, `type` and `items`. Every item has `id`, `start` and `end`. When two items of a track
overlap, `text`, `media` and other drawings show both; a device shows the one that starts later.

### `media`: backgrounds, pictures and clips

Each item has exactly one of `color`, `colors`, `image`, `clip` or `shader`.

```json
{ "id": "back", "type": "media", "items": [
  { "id": "sky", "start": 0, "end": 6, "colors": ["#0B3D3A", "#1FA187", "#7BE0A8"], "motion": "aurora" },
  { "id": "logo", "start": 6, "end": 9, "image": "@drawable/logo", "box": [0.3, 0.4, 0.4, 0.2], "enter": "fade" },
  { "id": "chart", "start": 9, "end": 13, "clip": "chart", "box": [0.1, 0.3, 0.8, 0.4] }
] }
```

![Folds, waves, aurora, dots, grid, stars, bubbles and rays](../assets/img/video/backgrounds.jpg)

| Field | Default | |
|---|---|---|
| `color` | | One colour, `#RRGGBB` or `#AARRGGBB`. |
| `colors` | | Two or more: a gradient, or the colours of `motion`. |
| `motion` | `still` | `folds`, `waves`, `aurora`, `dots`, `grid`, `stars`, `bubbles` or `rays`. |
| `image` | | A picture. |
| `clip` | | A clip without a device. |
| `from` | `0` | Where the clip starts: a second or the name of a mark. |
| `speed` | `1` | Speed of the clip. |
| `shader` | | A moving picture of your own, see below. |
| `box` | the whole canvas | `[x, y, width, height]`. |
| `opacity` | `1` | |
| `drift` | `0` | Slow zoom: `0.1` ends 10% larger. |
| `enter` | `cut` | `cut`, `fade` or `circle`, which closes in from the edges. |
| `enterLength` | `0.4` | Seconds. |

A **shader** is written in [SkSL](https://skia.org/docs/user/sksl/). It receives `size`, `time` (seconds since
the item started) and the first three `colors` as `color1`, `color2` and `color3`:

```json
{ "id": "glow", "start": 0, "end": 6, "colors": ["#0A0F1E", "#8F5CFF", "#53D1FF"],
  "shader": "half4 main(float2 p) { float2 u = p / size; return mix(color1, color2, half(0.5 + 0.5 * sin(u.x * 6 + time))); }" }
```

### `device`: the app in a device

```json
{ "id": "phone", "type": "device", "fit": 0.75, "statusBar": { "time": "9:41" },
  "items": [
    { "id": "cart", "start": 0, "end": 4, "clip": "app" },
    { "id": "receipt", "start": 4, "end": 8, "clip": "app", "from": "tap", "speed": 0.8 }
  ],
  "camera": [
    { "id": "rest", "at": 0, "size": 1, "y": 0.58 },
    { "id": "near", "at": 2, "size": 1.4, "focus": "pay", "yaw": -8 }
  ] }
```

| Field | Default | |
|---|---|---|
| `frame` | `auto` | `auto` is the device the clip was recorded on. Also any device name, `watch-square`, `window`, `browser`, or `none` for the screen alone. |
| `fit` | | How much of the canvas the whole device may take. With it, `size: 1` is the device as large as it fits, so the same camera works on every device and shape. **Recommended.** |
| `sway` | `1` | How much it moves on its own. `0` keeps it still. |
| `beat` | | Beats per minute of a soft pulse, to follow the music. |
| `hole` | `true` | Draws the front camera. |
| `glare` | `0` | Light reflected on the glass, up to `1`. It slides as the device turns. It suits a promotion more than a guide. |
| `statusBar` | | Draws a clean status bar. `{}` uses the defaults: `time` `"9:41"`, `wifi` and `cellular` 0–4, `battery` 0–100, `charging`, `icons` `auto`, `light` or `dark`. `null` hides one. |

**Items** choose the clip on screen: `clip`, `from` (a second or a mark) and `speed`. Use several to cut the
parts where nothing happens.

**The camera** is a list of places. Each key says where the device goes from `at`, and what it leaves out
stays as it was:

| Field | Default | |
|---|---|---|
| `at` | required | Second it starts to move. |
| `length` | `0.85` | Seconds it takes. |
| `ease` | `spring` | `spring`, `smooth`, `out`, `linear` or `cut`. |
| `size` | `1` with `fit`, else `0.65` | Width of the screen: a fraction of the canvas, or of the largest it fits with `fit`. |
| `x`, `y` | `0.5`, `0.5` with `fit` (else `0.6`) | Where its centre goes. |
| `yaw`, `pitch`, `roll` | `0` | Turns in degrees: to the sides, up and down, and like a steering wheel. |
| `focus` | the whole screen | The zone placed at `x`, `y`: a `testTag`, a zone of the clip or `[x, y, width, height]`. `[0, 0, 1, 1]` goes back to the whole screen. |

The first key is where the device begins. `focus` follows an element while it moves.

### `tap` and `lift`: point at something

```json
{ "id": "taps", "type": "tap", "device": "phone", "items": [
  { "id": "tap-pay", "start": 1.4, "end": 2.1, "zone": "pay", "color": "#F2B544" }
] }
```

```json
{ "id": "cards", "type": "lift", "device": "phone", "items": [
  { "id": "total-up", "start": 3, "end": 5, "zone": "total", "scale": 1.2 }
] }
```

Both take `device`, the id of a device track (the first one by default), and a `zone` as in `focus`.

| | Field | Default | |
|---|---|---|---|
| `tap` | `style` | `halo` | `halo` is a ring with a pulse; `finger` a fingertip that presses at the end of the item. |
| | `color` | `#3F7BFF` | |
| | `radius` | round | Corners, as a fraction of the screen width: match the ones of your button. |
| `lift` | `scale` | `1.16` | How much it grows. |
| | `radius` | `0.058` | Corners of the piece. |
| | `dy` | `0` | Extra movement, as a fraction of the screen height. |

!!! tip
    End the tap where the clip taps. If the script marks it (`mark("tap")` before `tap("pay")`), the editor
    shows the mark on the timeline.

### `text`: titles

```json
{ "id": "words", "type": "text", "items": [
  { "id": "title", "start": 0, "end": 3, "text": "@string/promo_title", "enter": "letters", "colors": ["#8F5CFF", "#53D1FF"] },
  { "id": "users", "start": 3, "end": 6, "text": "1,250 shops", "count": 1.5, "highlight": "#8F5CFF" }
] }
```

| Field | Default | |
|---|---|---|
| `text` | required | `\n` breaks the line. |
| `size` | `0.0815` | Letter height, as a fraction of the canvas **width**. |
| `x`, `y` | `0.5`, `0.12` | Centre of the block. With `"align": "left"`, `x` is its left edge. |
| `align` | `center` | `center` or `left`. |
| `width` | | Widest a line may be; longer ones break on their own. |
| `font`, `weight` | the one of the video, `780` | `weight` needs a variable font. |
| `color` | `#FFFFFF` | |
| `colors` | | Gradient from left to right, in place of `color`. |
| `outline` | | Only the edge of the letters; its thickness as a fraction of `size`. |
| `highlight` | | A band painted behind the text while it enters. |
| `shadow` | `true` | |
| `count` | | Counts up to the numbers of the text during these seconds. |
| `enter` | `word-rise` | `word-rise`, `rise`, `letters`, `type`, `zoom`, `slide`, `fade` or `cut`. |
| `exit` | `fade` | `fade` or `cut`. |

### `shape`: logos and drawings

Vector pieces that share one space. `path` is the `pathData` of an Android vector or the `d` of an SVG.

```json
{ "id": "logo", "type": "shape", "viewport": [24, 24], "items": [
  { "id": "bar", "start": 1, "end": 5, "path": "M4,20h4V8H4z", "color": "#53D1FF", "enter": "grow-up" },
  { "id": "bar-2", "start": 1.2, "end": 5, "path": "M10,20h4V4h-4z", "color": "#8F5CFF", "enter": "grow-up" }
], "camera": [{ "id": "logo-place", "at": 0, "size": 0.3, "x": 0.5, "y": 0.5 }] }
```

`enter` is `cut`, `fade`, `grow` or `grow-up`; `enterLength` is `0.26`; `pivot` is the point `[x, y]` it grows
from. `camera` works as in a device, without named zones.

### `effect`: celebrations

```json
{ "id": "party", "type": "effect", "items": [
  { "id": "confetti", "start": 5, "end": 8, "style": "confetti", "colors": ["#F2B544", "#8F5CFF", "#53D1FF"], "y": 0.4 }
] }
```

`style` is `confetti` or `rings`; `x` and `y` are where it begins, `size` how large its pieces are, and `paths` the
shapes of the confetti.

### `subtitles`, `notes` and `audio`

See [Music, Sound & Subtitles](sound.md).
