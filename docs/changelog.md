# Change Log

## 0.3.0 — 2026-12-27

Videos of your app, made like the screenshots: from your composables, on every device and in every language.

There are no breaking changes. Projects that only take screenshots work as before and download nothing new.

### Videos (experimental)
The file format, the tasks and the commands may still change between versions. Start with
[Your First Video](videos/quickstart.md).

- **Record the app without an emulator.** A function with `@StoreVideoClip` in `src/videos` taps, scrolls
  and waits in your real screens. It is recorded on every device and language of `storeStudio { }`, and the
  video can zoom to an element by its `testTag`. You can also use a recording made on a phone.
- **One readable file.** Each video is a `*.video.json` that lives in Git. It takes texts, colours, pictures
  and fonts from the resources of the app, in Android and Compose Multiplatform, and one file gives every
  language and shape.
- **An editor in the browser.** `storeVideoPreview` opens it on your computer, with a timeline, libraries of
  backgrounds and titles, a piano roll and a mixer. Nothing is uploaded.
- **What a video can have.** Devices that move in 3D, taps, elements that rise from the screen, animated
  titles, moving backgrounds, shapes, confetti, subtitles, and music written with notes or from a file.
- **Export for each place.** `storeVideoExport --for` follows the sizes and limits of YouTube, YouTube Shorts,
  TikTok, Google Play and the App Store. The web editor and the `chameleon` command can also give one file per
  track, to finish in another program.
- **Review.** `storeVideoApprove` writes down how the videos look and `storeVideoVerify` fails when that
  changes.
- **Commands and AI agents.** The `chameleon` command and its MCP server can do the same as each other: create,
  edit, look at a frame and export.

Not tried yet: Windows, and recording clips on Linux. See [Limits](videos/troubleshooting.md#limits).

### Gradle plugin
- New `videos { }` block in `storeStudio { }` and nine `storeVideo…` tasks. See
  [Commands & AI Agents](videos/commands.md#gradle-tasks).
- The plugin can be applied to a Kotlin Multiplatform library that already uses `withHostTest { }`. Before,
  the project failed to configure.

### Rendering
- The Robolectric fallback works again with recent versions of `ui-tooling`, and reports a screenshot whose
  composable fails. Before, it saved a blank image as if it were right. If a screenshot of yours was blank,
  `storeVerify` will now show it as changed: check it and record the baseline again.

### Diff
- `storeDiff` no longer loses the log of the base revision, which made it fail now and then on Linux without
  saying why.

### IDE plugin
- New **Videos** tab that lists the videos of each module, plays and exports them, and opens the editor.

## 0.2.0 — 2026-12-21

More reliable rendering in CI, safer publishing and a smaller Maven Central footprint.

### Breaking changes
- `store-studio-annotations` no longer publishes the Intel iOS simulator target. Remove `iosX64()` from
  the modules that use it; `iosArm64` and `iosSimulatorArm64` are still supported.
- `store-studio-testing` no longer exposes `store-studio-core`. If you used core classes through it, add
  `store-studio-core` as a dependency yourself.

### Rendering and CI
- New `startupTimeout` (`3m`, or `stallTimeout` if higher) for the first screenshot of each renderer.
  `stallTimeout` (`60s`) now applies only between screenshots, so a cold start on a slow CI runner is no
  longer stopped too early.
- `maxParallelProcesses` defaults to `1` in CI and `2` locally.
- New Gradle properties to tune a single run:
  `-PstoreStudio.rendering.{maxParallelProcesses,batchSize,startupTimeout,stallTimeout}`.
- `storeCi` honors `GITHUB_API_URL`, for GitHub Enterprise Server.
- The Robolectric fallback refuses to write images outside its output directory.
- New CI guide with runner sizing and troubleshooting: [CI/CD](ci.md).

### Publishing
- A dry run with `existingEditId` no longer uploads anything to that Google Play edit.
- Staging into an `existingEditId` reports `STAGED` instead of `COMMITTED`.
- Release builds without minification no longer need a mapping file.
- New `appStore.build.uploadTimeout` (`5m`) for each IPA chunk. `--upload-timeout` sets it too; on
  `storePublish` the option applies to both stores.

### Reports and KSP
- Reports with `ReportImageMode.FULL` reject images over 20 MiB and fail above 200 MiB in total. The
  gallery and the listing preview warn above 50 MiB.
- The KSP processor warns when `storeStudio.modulePath` or `storeStudio.projectRootDir` is missing or
  blank.

### IDE plugin
- Available on the [JetBrains Marketplace](https://plugins.jetbrains.com/plugin/36202-chameleon-store-studio).
- No Plugin Verifier warnings on IntelliJ IDEA 2024.2–2026.3 and Android Studio 2024.2–2026.2.

### Distribution
- Each release uploads 288 files to Maven Central instead of 800, without empty resource archives.

## 0.1.0 — 2026-11-16

First public release. Experimental.

- `@StoreScreenshot` and `@StoreFeatureGraphic` with KSP discovery and compile-time checks.
- Runtime library: `StoreScreenshotCanvas`, `StoreFeatureGraphicCanvas`, device mockups, status bars,
  backgrounds, typography and `StoreContext`.
- Headless rendering with Layoutlib and automatic Robolectric fallback, with a build-wide process
  limit and build cache support.
- Export at exact Google Play and App Store sizes, with transparency flattening and JPEG fallback.
- About fifty validation rules for images and listing text.
- Store metadata from text files, with default-locale fallback.
- App icon per store with `icons { }`, found by convention when not configured and shown in the IDE
  Store Preview and the HTML reports.
- Visual and text diff against the base branch rendered on the same machine, an export of the base,
  or a committed hash-only baseline. Exact comparison by default.
- HTML gallery, store listing preview and diff reports.
- `storeCi` quality gate with GitHub and GitLab pull request comments.
- Publishing to Google Play and (experimental) App Store Connect.
- IDE plugin for Android Studio and IntelliJ IDEA: gallery, store preview, diff, validation and
  publishing.
- Binary publishing: `storePublishPlayBinary` uploads an AAB to a Google Play track, with
  mapping and debug symbols, rollout options and staging into an existing edit.
  `storePublishAppStoreBinary` uploads an IPA to App Store Connect through the Build Uploads REST
  API, without Xcode, and can add it to TestFlight groups and submit it for review. `storePublishBinary`
  runs the configured ones. Google Play binary publishing verified in production; App Store Connect tested against simulated APIs.
- Configurable status bar: `storeStudio { statusBar { … } }` sets the style, time, signal, battery and
  icon colors for every device mockup (off by default). Each screenshot can override it with
  `DeviceMockup(statusBar = …)`.
- Publishing hierarchy: `storePublish` and store-specific tasks `storePublishPlay` (single atomic Google Play Edit) and `storePublishAppStore` publish the full release (binary + complete listing). `storePublishListing`, `storePublishPlayListing`, and `storePublishAppStoreListing` publish complete listings without binaries. Granular tasks (`storePublishPlayTexts`, `storePublishPlayReleaseNotes`, `storePublishPlayImages`, `storePublishAppStoreTexts`, `storePublishAppStoreReleaseNotes`, `storePublishAppStoreImages`) publish specific listing parts. Text-only tasks skip rendering and export. Dedicated binary tasks (`storePublishBinary`, `storePublishPlayBinary`, `storePublishAppStoreBinary`) upload binaries only.
- A single metadata layout, `<locale>/play/` and `<locale>/appstore/`. `storeParseMetadata` warns
  about files from other layouts.
- `storeExportMetadata`, run after `storeExport`, writes the listing texts and Google Play
  `whatsnew-<locale>` release notes to `build/store/export-metadata/`.
- Tested with AGP 9.1.1 to 9.4.1, Kotlin 2.4.10 to 2.4.20 and Gradle 9.3.1 to 9.6.0.
- The plugin modules are compiled against Kotlin API 2.2, so they run on Gradle's embedded stdlib.
- Model types live in `dev.ribod.storestudio.model`; the metadata manifest types live in
  `dev.ribod.storestudio.core.metadata`.
- HTML reports escape embedded JSON and attribute values.
- File-size limits come from the store catalog: 8 MB for Google Play screenshots, 15 MB for the
  Google Play feature graphic, and a 10 MiB App Store warning (Apple publishes no hard limit).
