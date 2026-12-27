# Music, Sound & Subtitles

## Music with notes

A `notes` track is like a MIDI file played by the instruments of Chameleon: there is nothing to license and it
is always as long as the video.

```json
{ "id": "tune", "type": "notes", "tempo": 120, "instrument": "mandolin", "volume": 0.7, "reverb": 0.25,
  "items": [
    { "id": "riff", "start": 0, "end": 9, "loop": 8, "notes": ["0 D5 0.5 0.8", "0.5 F#5 0.5 0.6", "1 A5 0.5 0.8"] }
  ] }
```

Each note is `"beat pitch length velocity"`: the beat it starts at, counted from the start of the item; a pitch
such as `C4`, `F#3` or `Bb2`, or its MIDI number; how many beats it lasts; and how strong, from 0 to 1 (`0.8` if
left out).

| | Field | Default | |
|---|---|---|---|
| Track | `instrument` | `piano` | `piano`, `mandolin`, `bass`, `brass`, `strings`, `pad`, `bell`, `lead` or `drums` |
| | `tempo` | `120` | Beats per minute |
| | `volume` | `1` | |
| | `pan` | `0` | Left `-1`, right `1` |
| | `reverb` | `0.15` | From `0`, dry, to `1` |
| Item | `loop` | | Repeats the notes every so many beats until `end` |
| | `transpose` | `0` | Semitones up or down |

The pitches of `drums` are `kick`, `snare`, `clap`, `hat`, `open-hat`, `shaker`, `tom` and `crash`.

Write them in the piano roll of the editor, start from one of its **Melodies**, or bring them from any music program:

```bash
chameleon video import-midi promo --file song.mid --start 1
chameleon video export-midi promo
```

## Sound files

```json
{ "id": "music", "type": "audio", "items": [
  { "id": "song", "start": 0, "end": 15, "src": "assets/song.m4a", "volume": 0.8, "fadeOut": 1.5 }
] }
```

`from` starts at another second of the file; `fadeIn` and `fadeOut` are seconds; `volume` is `1` by default.
`src` can be one file for each language, like any text. Copy files with `chameleon video import promo --file song.m4a`,
or add them in the editor. Use only sounds you may publish.

## Subtitles

```json
{ "id": "subtitles", "type": "subtitles", "items": [
  { "id": "one", "start": 0.4, "end": 3, "text": { "en-US": "This is your cart", "es-MX": "Este es tu carrito" } }
] }
```

| Field | Default | |
|---|---|---|
| `burn` | `true` | Draws them on the picture. With `false` they are only in the `.srt`. |
| `size` | `0.045` | Letter height, as a fraction of the **shorter side** of the canvas. |
| `y` | `0.94` | Bottom of the block. |
| `width` | `0.86` | Widest a line may be. |
| `color`, `background` | `#FFFFFF`, `#B3000000` | Letters and box. |
| `font`, `weight` | the one of the video, `600` | |

Exporting a video with a subtitles track also writes an `.srt` for each language, to upload to YouTube
or any other place that takes them. You can also bring and take them on their own, as `.srt` or `.vtt`:

```bash
chameleon video import-subtitles promo --file promo-es.srt --locale es-MX
chameleon video export-subtitles promo --type vtt
```
