# The Editor

```bash
./gradlew :app:storeVideoPreview --video=promo
```

It prints an address; open it in your browser. The IDE plugin has a button that does both.

![The six phases of the editor, with the videos of the project](../assets/img/video/editor-project.png){ .doc-screenshot }

The page is only for your computer: it listens on `127.0.0.1`, the address has a key that changes each time,
and it only reads the videos and the resources of the project. What you import is copied to `videos/assets/`.
Nothing is uploaded.

## The phases

The bar at the bottom takes you from the first idea to the finished file. Each phase shows only what it needs: its library
on the left, the video in the centre, the fields of what is selected on the right and its tracks below. The tracks of
the other phases are thin lines; click one to go to it.

| Phase | What you do there |
|---|---|
| **Project** | Choose a video, make a new one or copy one. The size, length, languages and formats are on the right. |
| **Media** | See the clips, images, sounds, fonts and colours of the project and of the app, each with its picture. Drag files of your computer here to import them. |
| **Edit** | Place the clips on devices, add backgrounds, images, shapes, taps and effects, and move the camera. |
| **Text** | Add titles, subtitles and the texts that the app already has. |
| **Sound** | Add music and effects, listen to ready melodies, write notes and balance the volumes. |
| **Deliver** | See what is left to fix, choose platform, formats and languages, and export. |

Everything is saved in the JSON as you do it: there is no Save button. If the file changes outside, by hand
or by an AI agent, the page loads it again and tells you; it never writes over the change of somebody else.

## Put something in the video

![A clip on its way to the timeline](../assets/img/video/editor-drag.png){ .doc-screenshot }

- **Drag it** from the library to the timeline. The tracks that can take it stay bright, and a dashed box shows where it
  will go. Anywhere else, it gets a track of its own, in the right layer.
- **Two clicks**, or ++enter++ with the keyboard, put it at the playhead.
- **One undo** takes it back, with the track that was made for it.

The strip above the timeline is the whole video. Drag on it to go anywhere; the green line is what is ready to play.

## Backgrounds, titles and melodies

![Backgrounds with their real look](../assets/img/video/editor-backgrounds.png){ .doc-screenshot }

- **Backgrounds** are drawn as they will be. Put the pointer on one to see it move, change the colours and try them in all,
  or use one in the background that is selected.
- **Titles** show how each one enters, with the font of your video.
- **Melodies** can be heard before using them. They are written with notes, so there is nothing to license, and you can
  change them in the piano roll.
- **Mixer** has the volume of each track. **Mute** and **Only this one** are just for listening: they are not written in
  the video.

![The mixer](../assets/img/video/editor-mixer.png){ .doc-screenshot }

## Export

![Where the video will go, and what to export](../assets/img/video/editor-deliver.png){ .doc-screenshot }

In **Deliver**, choose where it will go: each place shows the shapes, length and size it takes. Then choose the languages
and the format. **Only a part** exports between two seconds. **Also in pieces** makes a video of each track with a
transparent background and a file of each sound, to finish in another editor. It works in the background and can be
cancelled.

## What you can do

- **Move and trim.** Drag a block or its ends. It snaps to other elements and to the playhead.
- **Camera.** Select a device or a shape and **Add camera key**, or use **Pick**.
- **Pick.** Click a part of the app in the picture to focus the camera there, lift it or show a tap, without
  writing its name.
- **Texts of the app.** They are shown in every language of the video. The video keeps the name of the text, so it follows
  the app when a translation changes. **Turn into own text** makes a copy that you can change; the resources of the
  app are never touched.
- **Languages.** Change the language to see it. A text that is the same for all can be written for each one.
- **Formats.** Choose one and what you change is only for that shape. A field left empty is the same as in the
  video.
- **Music.** In **Sound**, select an element of a `notes` track to open its piano roll.

![The piano roll](../assets/img/video/piano-roll.png){ .doc-screenshot }

## Keys

| Key | |
|---|---|
| ++space++ | Play or stop |
| ++arrow-left++ ++arrow-right++ | One frame |
| ++alt+arrow-left++ ++alt+arrow-right++ | Move the selected element one frame |
| ++alt++ while dragging | Without snapping |
| ++escape++ while dragging | Leave it where it was |
| ++escape++ | Select nothing |
| ++enter++ on a card of the library | Add it at the playhead |
| ++ctrl+z++, ++ctrl+shift+z++ | Undo and redo |
| ++ctrl+d++ | Duplicate |
| ++delete++ | Remove |
| ++ctrl++ + mouse wheel | Zoom the timeline |
| In the piano roll | Click adds a note, double click removes it, arrows move it, ++shift++ + arrows change its length, ++delete++ removes it |

On a Mac, ++cmd++ works as ++ctrl++.

## When the app changes

The page cannot run your Kotlin code: it shows the last recording. After changing a screen, run
`storeVideoClips` in another terminal; the open page takes the new clip on its own.

## Browsers

It is tested in Chromium, Firefox and WebKit, the engine of Safari. The preview uses pictures of the size at which they
are seen, loads them before they are needed and rehearses the effects while nothing plays. If you press play as soon as it
opens, the first time may stop for an instant. A slow browser drops frames on screen, never in the exported MP4.
