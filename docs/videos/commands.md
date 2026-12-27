# Commands & AI Agents

There are three ways to work on the same file: Gradle tasks, the `chameleon` command and an AI agent through MCP.
The command and the agent can do exactly the same.

## Gradle tasks

| Task | Options | What it does |
|---|---|---|
| `storeVideoCreate` | `--video` | Creates an empty video. |
| `storeVideoClips` | `--clip`, `--devices`, `--locales` | Records the clips, on every device and language, if the app changed. |
| `storeVideoPreview` | `--video` | Starts the editor and prints its address. |
| `storeVideoCheck` | `--video`, `--format`, `--for` | Looks for mistakes. |
| `storeVideoExport` | `--video`, `--locale`, `--format`, `--for` | Exports the MP4 files. |
| `storeVideoSync` | `--video` | Adds the languages and devices of the project that a video does not have. |
| `storeVideoApprove` | `--video` | Writes down how the videos look. |
| `storeVideoVerify` | `--video` | Fails when they are not as approved. |
| `storeVideoCommand` | | Writes the `chameleon` command. |

Without `--video` they work on all of them, except `storeVideoCreate`, which needs it. `storeVideoPreview` opens one at a
time, so say which.

## The `chameleon` command

```bash
./gradlew :app:storeVideoCommand
```

It writes a small script, `app/build/store/videos/bin/chameleon` (and `chameleon.bat`), that already knows where your videos
and your project are. It is for this computer only: run the task again after `clean` or after updating the plugin.

```bash
alias chameleon="$PWD/app/build/store/videos/bin/chameleon"
chameleon video                  # every operation
chameleon video render --help    # the options of one
```

The name of the video goes first and the rest are options. Values with several fields are JSON.

### Project

| Operation | Options | |
|---|---|---|
| `list` | | Names the videos |
| `create <video>` | `--size`, `--duration`, `--locales`, `--font` | An empty video |
| `duplicate <video>` | `--to` | A copy with another name |
| `show <video>` | | Prints the file |
| `check <video>` | `--format`, `--for` | Missing files, zones and translations, texts that do not fit |
| `sync [<video>]` | `--locales`, `--devices` | Adds the languages and devices of the project |
| `assets` | `--type` | The videos of the folder and the files they can use, with size and length |
| `thumbnail <file>` | `--width` | A small PNG of a video, a clip or an image, or the wave of a sound |
| `sample` | `--type`, `--item`, `--track`, `--font`, `--frames`, `--seconds`, `--width` | How an element would look, without putting it in a video. Of notes, a WAV |
| `resources` | `--find`, `--type`, `--locale` | Texts, colours, pictures and fonts of the app |
| `platforms` | | What each place asks for |
| `pack <video>` | `--out` | One file for another project |
| `unpack` | `--file`, `--replace yes` | Opens a pack here |

### Editing

| Operation | Options | |
|---|---|---|
| `add-track <video>` | `--id`, `--type`, `--values`, `--position` | In front of the others; `--position 0` at the back |
| `add <video>` | `--track`, `--item`, `--list camera` | An element, or a camera key |
| `set <video>` | `--id`, `--values`, `--format` | `null` takes a field away |
| `move <video>` | `--id`, `--start` | Keeps its length |
| `remove <video>` | `--id`, `--format` | An element or a whole track |
| `reset <video>` | `--id`, `--format` | Forgets what a format changes |
| `format <video>` | `--name`, `--size`, `--duration`, `--fps`, `--device`, `--remove yes` | Creates, changes or removes a shape |
| `set-video <video>` | `--values` | Duration, size, languages, font… |

```bash
chameleon video add-track promo --id words --type text
chameleon video add promo --track words --item '{"start": 0, "end": 3, "text": "@string/title"}'
chameleon video set promo --id words-1 --values '{"enter": "zoom"}'
```

### Clips, sound and pictures

| Operation | Options | |
|---|---|---|
| `clips` | `--clip`, `--devices`, `--locales`, `--task` | Records them; `--task :app:storeVideoClips` for only one module |
| `import <video>` | `--file`, `--clip`, `--locale` | Copies a file to `assets/` |
| `mark <video>` | `--clip`, `--name`, `--second`, `--locale` | Names a second |
| `zone <video>` | `--clip`, `--name`, `--x`, `--y`, `--width`, `--height`, `--locale` | Names an area of the screen |
| `import-subtitles <video>` | `--file`, `--locale`, `--track` | From `.srt` or `.vtt` |
| `export-subtitles <video>` | `--type`, `--format`, `--out` | `srt` or `vtt`, one for each language |
| `import-midi <video>` | `--file`, `--start`, `--prefix` | One `notes` track for each channel |
| `export-midi <video>` | `--track`, `--out` | The notes as a `.mid` |

### Looking and exporting

| Operation | Options | |
|---|---|---|
| `preview <video>` | `--port` | The editor, on a fixed port if you want |
| `frame <video>` | `--at`, `--locale`, `--format`, `--out` | One instant as PNG |
| `sheet <video>` | `--from`, `--to`, `--count`, `--locale`, `--format`, `--out` | Several instants in one PNG |
| `render <video>` | `--locale`, `--format`, `--for`, `--from`, `--to`, `--width`, `--workers`, `--layers yes`, `--out` | Exports |
| `benchmark <video>` | `--seconds`, `--locale`, `--format`, `--workers` | How long it takes here |
| `approve [<video>]`, `verify [<video>]` | | See [Review & CI](ci.md) |
| `ffmpeg` | | Which ffmpeg is used |

## AI agents

`chameleon mcp` is a [Model Context Protocol](https://modelcontextprotocol.io) server over standard input and output, with
every operation above as a tool. `frame` and `sheet` return the picture, so the agent sees what it is doing.

=== "Claude Code"

    ```bash
    claude mcp add chameleon -- "$PWD/app/build/store/videos/bin/chameleon" mcp
    ```

=== "Other clients"

    ```json
    {
      "mcpServers": {
        "chameleon": {
          "command": "/path/to/project/app/build/store/videos/bin/chameleon",
          "args": ["mcp"]
        }
      }
    }
    ```

Then ask for it in your own words:

> Make a 12 second vertical promo of the checkout. Use the clip `checkout`, zoom to `pay` when it is tapped, take the
> titles from the app and show me a sheet before exporting.

Good to know:

- Keep the editor open while it works: you see each change, and you can undo it.
- Files are read and written with your permissions. `import`, `unpack` and `--out` use any path you or the agent give, and
  `clips` runs Gradle.
- It publishes nothing.

## Environment variables

| Variable | |
|---|---|
| `STORESTUDIO_FFMPEG` | Another ffmpeg, for example `/usr/bin/ffmpeg`. Its `ffprobe` must be next to it. |
| `STORESTUDIO_GPU` | `no` to export without the graphics card of a Mac. |
