# Review & CI

## Approve and verify

Videos are not in Git, so what is reviewed is their JSON and a small file that says how they look:

```bash
./gradlew :app:storeVideoApprove   # writes .store/videos.json
./gradlew :app:storeVideoVerify    # fails if something changed
```

For each video, format and language, `.store/videos.json` keeps its size, length, texts and the colours of eight
instants. `storeVideoVerify` says what is different:

```text
promo/en-US: it looks different at 2.25, 3.75 s
promo/es-MX: it now says "Paga con un toque"
```

- It finds changes of layout, colour and text, also when they come from a screen of the app and nobody touched the
  video. It does **not** see small details, such as an icon of a few pixels, or the sound.
- It has a tolerance for the way each system draws letters: you can approve on a Mac and verify on Linux.
- Like [`storeVerify`](../baselines-and-diff.md), it is skipped until something is approved, unless
  `baseline.required` is on.
- To accept a change, look at the video, run `storeVideoApprove` and commit the file.

In the pull request, the diff of the `.video.json` says what was edited, and the one of `.store/videos.json` which
videos look different because of it.

## Is it worth it in CI?

`storeCi` does not touch the videos, on purpose: recording and exporting takes minutes. A reasonable split is:

| When | What | Cost |
|---|---|---|
| Before a release, or by hand | `storeVideoVerify` | Records the clips and draws eight frames of each video, language and shape |
| By hand | `storeVideoExport` | Minutes for each language and shape |

Things to think about:

- **Time.** Recording grows with devices × languages × scripts. In the sample, 31 clips take two and a half minutes on
  an M3 Mac; expect several times that on a runner with two cores. Record in CI only what you publish.
- **Memory.** 2 GB for the program besides Gradle. On a runner with 7 GB, don't export in parallel with other builds.
- **Disk.** The clips of the sample are 2 to 65 MB each. Don't keep them as artifacts.
- **Caching.** `storeVideoClips` runs again only if the app changed, but its result does not go to the build cache
  because of its weight: a clean runner always records.
- **Encoder.** The ffmpeg that comes with Chameleon has no x264. With the one of the system the files are smaller.
- **Secrets.** None: nothing is uploaded or published.

## Linux

Skia and ffmpeg need some libraries that a server does not have:

```bash
sudo apt-get update
sudo apt-get install -y --no-install-recommends \
  ffmpeg fontconfig libfontconfig1 libgl1 libegl1 libx11-6
```

Then say which ffmpeg to use:

```bash
export STORESTUDIO_FFMPEG=/usr/bin/ffmpeg
```

Tried with ffmpeg 6.1 and 8.0. Without the variable it uses the one of Chameleon, with OpenH264.

## GitHub Actions

```yaml title=".github/workflows/videos.yml"
name: Videos

on:
  workflow_dispatch:
    inputs:
      video:
        description: Name of the video
        default: promo
      platform:
        description: youtube, tiktok, app-store-iphone…
        default: youtube

permissions:
  contents: read

jobs:
  export:
    runs-on: ubuntu-latest
    timeout-minutes: 45
    env:
      STORESTUDIO_FFMPEG: /usr/bin/ffmpeg
      VIDEO: ${{ inputs.video }}
      PLATFORM: ${{ inputs.platform }}
    steps:
      - uses: actions/checkout@v6
      - uses: actions/setup-java@v5
        with:
          distribution: temurin
          java-version: 21
      - uses: gradle/actions/setup-gradle@v6

      - name: Libraries for drawing
        run: |
          sudo apt-get update
          sudo apt-get install -y --no-install-recommends \
            ffmpeg fontconfig libfontconfig1 libgl1 libegl1 libx11-6

      - name: Same as approved
        run: ./gradlew :app:storeVideoVerify --video="$VIDEO"

      - name: Export
        run: ./gradlew :app:storeVideoExport --video="$VIDEO" --for="$PLATFORM"

      - uses: actions/upload-artifact@v6
        with:
          name: videos
          path: |
            app/build/store/videos/*.mp4
            app/build/store/videos/*.srt
          retention-days: 14
```

To check every pull request that touches the videos, use the same steps with `storeVideoVerify` alone and
`on: { pull_request: { paths: ["app/videos/**"] } }`. It has to record the clips each time: without them, even
`storeVideoCheck` reports missing files.

!!! note "What was tried"
    Exporting and verifying were run in Ubuntu 24.04 containers with 2 cores and 4 GB. Recording clips has only been
    tried on macOS, and this workflow has not run on GitHub yet.

## Other providers

Any runner with a JDK 17 or newer and 4 GB free works the same way. In a container, use an image with glibc, such as
Ubuntu or Debian: neither Skia nor ffmpeg run on Alpine.

```yaml title=".gitlab-ci.yml"
videos:
  image: eclipse-temurin:21-jdk-noble
  when: manual
  variables:
    STORESTUDIO_FFMPEG: /usr/bin/ffmpeg
  before_script:
    - apt-get update
    - apt-get install -y --no-install-recommends ffmpeg fontconfig libfontconfig1 libgl1 libegl1 libx11-6
  script:
    - ./gradlew :app:storeVideoExport --video=promo
  artifacts:
    paths: [app/build/store/videos/*.mp4]
    expire_in: 2 weeks
```

The image also needs the Android SDK, as for the rest of your build. This example has not been run on GitLab.
