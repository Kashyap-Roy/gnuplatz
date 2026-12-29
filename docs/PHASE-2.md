# Phase 2 verification record - Playground

Date: 2026-12-29 (initial Phase 2 record 2026-12-27; updated with the live
Graph tab, persisted theme toggle and offline AI Write follow-up)
Scope: Phase 2 only (the offline script playground on top of the Phase 1
engine). Phases 3-6 are not started.

This file records what Phase 2 delivers, the build and test commands, the
automated test results, the proof screenshots and the checks that could not be
performed in this environment.

## 1. Delivered features

| Area | Implementation |
| --- | --- |
| App shell | `ui/GnuplatzApp.kt`: Material 3 bottom navigation with **Playground**, **Graph**, Examples, Library and Syntax tabs; Navigation Compose `NavHost`; activity-scoped shared `PlaygroundViewModel`; IME padding kept for the editor; root lifecycle observer flushes drafts on `ON_STOP`. |
| Script editor | `ui/playground/ScriptEditor.kt` + `GnuplotSyntax.kt`: monospace `BasicTextField`, pure-Kotlin tokenizer for comments, strings, numbers, commands, keywords and function calls, identity offset mapping, compiler-error line background. A horizontally scrollable quick-keys row inserts common commands at the cursor. |
| Offline AI Write | `content/OfflineAiWriter.kt` + `ui/playground/AiWriteSheet.kt`: prompt matching over the engine-tested bundled examples with suggestion chips, preview card and one-step template apply. Fully offline; no network or API key. |
| Undo / redo | `ui/playground/EditHistory.kt`: bounded (100 entries) undo/redo stack that coalesces typing bursts inside an 800 ms window; snippet insertion, history restore and load actions create barriers. |
| Examples | `content/BuiltInExamples.kt` + `ui/examples/ExamplesScreen.kt`: 16 scripts in 6 categories. Four data examples carry attached data files. Opening while dirty requires confirmation. |
| Syntax reference | `content/GnuplotReference.kt` + `ui/reference/ReferenceScreen.kt`: 29 snippets in 7 categories; Insert adds the checked text at the cursor as one undo step and returns to Playground. |
| Data files | `data/DataFile.kt`, `PlaygroundDialogs.kt`, `PlaygroundViewModel.kt`: add, edit, rename and delete text files; live UTF-8 byte accounting; 64-character ASCII name rule; reserved names `out.svg`/`script.gp`; case-insensitive duplicates; 2 MiB total budget; files are sent to the engine as per-run data. Each file exposes a Plot button that loads `plot 'name'`, runs and opens Graph. |
| Run options | `data/PlaygroundDraft.kt` + `PlaygroundDialogs.kt`: canvas presets Standard 800 x 600, Wide 1200 x 675, Square 800 x 800, Tall 720 x 960 (default, so fresh graphs fill the phone Graph tab); timeout 3, 5 or 10 s. Memory (256 MiB), stack (8 MiB), SVG output (4 MiB), console (32 KiB) and data (2 MiB) limits remain fixed. |
| Run history | `PlaygroundViewModel.kt` + `RunHistorySheet`: last 20 runs for the current session with title, time, canvas, timeout, success/failure and outcome. No SVG is retained. Restore puts script, data files and options back after dirty confirmation. |
| Saved-script library | `data/ScriptEntity.kt`, `ScriptDao.kt`, `GnuplatzDatabase.kt`, `ScriptRepository.kt`, `ui/library/*`: Room v1 database `gnuplatz.db`, flow-ordered by `updatedAt DESC, id DESC`; save, save-as, open, rename and delete with confirmation. |
| Dirty state and guards | `PlaygroundUiState.isDirty` compares title, script and data files against the loaded/saved baseline. Confirmations guard New script, opening an example, opening a library script and restoring run history. |
| Draft persistence | `data/PlaygroundDraft.kt` + `PlaygroundViewModel.kt`: SharedPreferences draft (`gnuplatz_playground_draft`) stores title, script, data files, run options, open script id, cursor and baseline; saved after a 250 ms debounce, immediately on loads/saves, flushed on lifecycle `ON_STOP` and cleared ViewModel. |
| Graph navigation | `engine/EngineMetadata.kt`, `engine/PlotScriptRewriter.kt`, `ui/playground/GraphNavigator.kt`: captures `GPVAL_*` view/axis/terminal metadata through a sentinel epilogue and strips it from warnings/errors; rewrites the single plot command with same-line range/view/grid overrides (and removes inline plot ranges) for a fresh gnuplot run; 2D zoom/pan in linear or log space, time axes in epochs, 3D rotation/volume zoom and 2D pan for `set view map`; reset restores the first run's view metadata; navigation reruns never add history entries, reject concurrent runs and preserve the old graph on failure; rewritten scripts are re-validated against the 256 KiB limit. Multiplot and multiple-plot-command scripts are non-navigable. |
| Preview and export | `ui/playground/GraphPreviewPane.kt` + `ui/components/ZoomableSvg.kt` reuse `ZoomableSvg` and `SvgRasterizer`: Grid On/Off toggle (theme-styled `set`/`unset grid`), Inspect crosshair with axis-aware tap readout, Reset button and double-tap reset, Save PNG, zoom-factor badge, live axis/view range label, Zoom out/in buttons, transient gesture feedback with snap-back, updating progress and disabled controls while running, stale "Earlier run" footer hint, series legend chips parsed from the script, metadata footer (kind · series · ms), warnings dialog, typed errors with expandable raw output, PNG export at 1600 px through `CreateDocument("image/png")`. |
| Themes / layouts | `ui/theme/Theme.kt`: persisted `ThemeMode` via SharedPreferences `gnuplatz_theme`, prominent top-bar sun/moon toggle on all five tabs, light and dark Material 3 schemes, and a theme-aware gnuplot preamble (navy background, dark-safe series palette, border/tick/key/title/label colours) with matching preview background. Playground is a full-width script editor; Graph is a separate full-width graph tab, so gestures never compete with editor scrolling on phones or tablets. |

## 2. State and data flow

- `PlaygroundUiState` in `PlaygroundViewModel.kt` is the single source of truth
  for the working draft: title, script, data files, options, open library id,
  selection, baseline, running flag, last run snapshot, navigation state
  (`graphRevision`, `graphNavigable`, `graphAtInitialView`, `graphGridOverride`,
  `graphGridOn`, `graphDark`, `graphZoomFactor`), history and undo/redo flags.
  `isDirty` and `previewIsStale` are derived from it.
- `ThemeController` persists the user's `SYSTEM`/`LIGHT`/`DARK` choice in
  private SharedPreferences. `MainActivity` applies it through `GnuplatzTheme`,
  and `GnuplatzApp` mirrors the effective dark state into
  `PlaygroundViewModel.setGraphDark`, which reruns the current graph so the
  gnuplot output matches the UI theme without touching the saved draft.
- A run captures an immutable `RunSnapshot` (script, data files, options) before
  launching `AndroidGnuplotEngine.run` on `viewModelScope`. The first successful
  run stores its `PlotMetadata` as `RunSnapshot.initialMetadata`; the Graph tab
  becomes the post-run destination and the editor becomes stale when it no
  longer matches the snapshot while the previous result stays visible with an
  "Earlier run" badge.
- A graph navigation gesture or button produces a new `PlotViewport` from the
  current metadata (or the stored initial metadata for reset), creates a
  `PlotNavigation` request and reruns the engine without adding a history entry.
  Grid toggles reuse the same rerun path with a `gridOverride`; theme changes
  rerun with the new `darkTheme` flag. On success the result replaces
  `lastRun` while keeping `initialMetadata`; on failure the previous graph is
  kept and a message is emitted to the Graph snackbar. `graphRevision`
  increments after each navigation attempt so the SVG view resets its transient
  gesture transform.
- `PlotSeriesParser` reads the active script's `plot`/`splot` elements to show
  legend chips and colours without running gnuplot. `OfflineAiWriter` maps an
  offline prompt to the closest bundled example, and applying it uses the same
  undoable load path as opening an example (`applyGeneratedScript`).
- Engine metadata is parsed by `EngineMetadata` after every run and stripped
  from warning/error text. `PlotScriptRewriter` locates the single plot command,
  preserves line numbers, inserts overrides before the command on the same line
  and removes conflicting inline range groups; non-single-plot scripts are
  rejected as non-navigable.
- `RunHistoryEntry` stores the same inputs plus success/outcome, never the SVG;
  navigation reruns are deliberately excluded from history.
- Data-file names and total UTF-8 size are validated in the ViewModel before
  state changes, again before running, and again by the engine. The draft
  codec tolerates malformed stored JSON by falling back to an empty list.
- `LibraryViewModel` owns the Room repository flow and rename/delete actions;
  the library is local-only and has no network code.

## 3. Phase 1 engine and security preservation

Phase 2 did not modify the native gnuplot sources, patch, or native binaries.
The Kotlin engine wrapper now appends a managed metadata epilogue to each run
and injects range/view overrides for graph navigation, both inside the same
sandbox run directory and limits.

| Item | Value |
| --- | --- |
| `native/gnuplot/patches/gnuplatz-sandbox.patch` | `bf16fcc9fc70892b78f81313cae3d9f41ac0ad16fbfe239d72cc13ba753c32c`, 25,647 bytes |
| `app/src/main/jniLibs/arm64-v8a/libgnuplot.so` | `e61b19d841a62f175269ac17750932c7ec16e255ca22cc4b68b690f454304355`, 1,044,824 bytes |
| `app/src/main/jniLibs/x86_64/libgnuplot.so` | `e4288d793f5c71c28cc0fdbf0a20a50c25c61e71962a3c487f94a1c3a3bcdaec`, 1,134,224 bytes |

`python native\verify-elf.py` still reports both files as ELF64 PIE with three
LOAD segments aligned to `0x4000` and `NEEDED` only `libc.so`, `libdl.so`,
`libm.so`. All 16 original `EngineInstrumentedTest` cases pass unchanged; 11
additional cases exercise real-engine metadata capture, graph navigation and
dark-theme output through the same sandbox. The dark theme only changes the
managed preamble sent to the unchanged executable (SVG background, series
palette, border/tick/text colours); the sandbox, output-file rule and native
binaries are untouched.

Additional preservation checks:

- **No new permissions.** `aapt2 dump permissions` shows only the AndroidX
  library's `com.gnuplatz.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`; there
  is no INTERNET, storage, location or account permission. PNG export uses SAF.
- **Same sandbox path.** Scripts still run only from the extracted
  `nativeLibraryDir/libgnuplot.so`, in a fresh private `cacheDir/gnuplot-runs`
  directory per run, with the directory deleted in `finally`.
- **Same output policy.** Only `out.svg` can be written. Because the least-fit
  example would otherwise ask gnuplot to write `fit.log` (and fail closed), its
  script uses `set fit nologfile`; a unit test asserts that stays in place.
- **Licences updated.** `licenses/THIRD_PARTY_NOTICES.md` now lists Room,
  Navigation Compose, KSP/Room compiler, kotlinx-coroutines-test and org.json
  (test-only), and is repackaged into the APK alongside the other notices.

## 4. Build and test commands

Environment used:

```powershell
$env:JAVA_HOME = "C:\Users\Kashyap\Documents\GNUPLOT ANDROID\tools\jdk\jdk-17.0.21.1+2"
$env:ANDROID_HOME = "D:\Android_sdk"
$env:ANDROID_SDK_ROOT = "D:\Android_sdk"
```

```powershell
# Debug APK and JVM unit tests
.\gradlew.bat --no-daemon :app:assembleDebug :app:testDebugUnitTest

# Instrumented tests on emulator-5554 (API 37 x86_64)
.\gradlew.bat --no-daemon :app:connectedDebugAndroidTest
```

Toolchain: JDK 17.0.21.1+2, Gradle 8.9, Android Gradle Plugin 8.7.3, Kotlin
2.0.21, KSP 2.0.21-1.0.28, Room 2.6.1, Navigation Compose 2.8.5, Compose BOM
2024.12.01, compileSdk/targetSdk 35, minSdk 26.

## 5. Automated test results

### JVM unit tests - 65/65 passed

`app/build/test-results/testDebugUnitTest/` reports:

| Class | Tests | Result |
| --- | --- | --- |
| `com.gnuplatz.engine.EngineErrorMapperTest` | 13 | 0 failures, 0 errors |
| `com.gnuplatz.engine.EngineMetadataTest` | 5 | 0 failures, 0 errors |
| `com.gnuplatz.engine.PlotScriptRewriterTest` | 10 | 0 failures, 0 errors |
| `com.gnuplatz.playground.GnuplotSyntaxTest` | 6 | 0 failures, 0 errors |
| `com.gnuplatz.playground.GraphNavigatorTest` | 12 | 0 failures, 0 errors |
| `com.gnuplatz.playground.PlaygroundLogicTest` | 13 | 0 failures, 0 errors |
| `com.gnuplatz.playground.PlotSeriesParserTest` | 4 | 0 failures, 0 errors |
| `com.gnuplatz.playground.OfflineAiWriterTest` | 2 | 0 failures, 0 errors |

`PlaygroundLogicTest` covers data-file name rules and reserved/case-insensitive
collisions, UTF-8 byte totals and the 2 MiB boundary, JSON round-trip and
malformed input, byte formatting, all canvas/timeout presets (including the
Tall default), title validation, undo coalescing/redo/bounds/barriers, the
fit-example guard and catalogue invariants for all examples and reference
snippets. `EngineMetadataTest` covers linear 2D/3D/map metadata, plot-box
conversion, log axis detection, invalid metadata rejection and managed block
stripping. `PlotScriptRewriterTest` covers navigability of the 16 examples,
multiplot / multiple-plot / replot rejection, same-line override insertion
preserving line count, inline range stripping, semicolons, comments/quotes/
continuations, grid state/override theme styling and exact number formatting.
`GraphNavigatorTest` covers linear and log-space zoom, pan and pinch mapping
through the plot box, letterboxing, 3D volume zoom and rotation wrap, map-view
dispatch, invalid inputs, range labels, zoom factor/plot kind and tap sampling.
`PlotSeriesParserTest` covers multiline continuations, quoted commas, explicit
colours, `notitle`, fallback titles and plotless scripts. `OfflineAiWriterTest`
covers prompt routing and every suggestion chip.

### Instrumented tests - 49/49 passed

`app/build/outputs/androidTest-results/connected/debug/` for the final run
reports `tests=49 failures=0 errors=0 skipped=0` on the API 37 x86_64 AVD.

| Class | Tests | What it verifies |
| --- | --- | --- |
| `EngineInstrumentedTest` | 27 | The 16-test Phase 1 engine/sandbox suite plus real-engine metadata capture/stripping, explicit 2D re-ranging, inline plot-range overrides, log/time/polar/parametric navigation, 3D surface rotation/zoom, contour-map 2D pan, dark-theme preamble output, multiplot/multi-command/plotless rejection and rewritten-script size limits. |
| `PreviewUiTest` | 5 | Live range labels, button callbacks, gesture pan/pinch capture, accepted and refused transform snap-back, reset-key re-rendering, disabled non-navigable controls, running/updating/stale states, 3D/map hints, grid toggle, inspect readout, legend chips and double-tap reset. |
| `EngineDemoFlowTest` | 1 | Opens Damped oscillation from the Examples tab, pins Standard/5 s options, runs with the real engine, exports through DocumentsUI, reads back a 1600 x 1200 PNG. |
| `BuiltInExamplesInstrumentedTest` | 1 | Runs every one of the 16 examples through `AndroidGnuplotEngine`, validates SVG root/size via AndroidSVG and asserts no run directories leak. |
| `ScriptRepositoryInstrumentedTest` | 1 | In-memory Room round-trip for create, update, rename, delete, missing-id failures and newest-first observation. |
| `PlaygroundViewModelInstrumentedTest` | 3 | Fresh-draft seed, typing undo/redo, snippet insert barrier, data-file validation/rename/size limit, run with data file and Square/3 s options, stale preview, save-as in Room, history restore plus undo, draft flush and restore into a fresh ViewModel; zoom-out reruns without history entries with baseline metadata preserved, reset restores the initial range, concurrent navigation is rejected, and a failed navigation keeps the old graph and emits a message. |
| `PlaygroundUiFlowTest` | 10 | Save/rename/open/delete via Library; add/edit data file then run and one-tap data-file Plot; dirty confirmation before opening an example; run history restore; Syntax category filter and snippet insertion at the cursor; quick keys and offline AI Write template apply; theme toggle switching and persisting; Graph tab zoom-out/gestures/reset with real re-renders and pixel changes; non-navigable multiplot disables controls and shows the explanation. |
| `ThemeInstrumentedTest` | 1 | Theme toggle switches mode and persists across `ThemeController` re-creation. |

Instrumented tests clean up their run directories, exported Downloads file,
saved test scripts and draft preferences. Test scripts use unique titles where
needed so repeated runs on the same emulator stay independent.

## 6. APK verification

Final recorded debug artifact after the licence/documentation edits and test
run:

| Item | Value |
| --- | --- |
| APK | `app/build/outputs/apk/debug/app-debug.apk` |
| SHA-256 | `edc02e4a308db8dd003076f9b01a3afc26290cfd6e35e39b3af54cd9512e38d0` |
| Size | 18,603,022 bytes |
| `aapt2 dump badging` | `package com.gnuplatz.app versionCode=2 versionName=0.2.0-phase2`; `minSdkVersion:'26'`; `targetSdkVersion:'35'`; `native-code: 'arm64-v8a' 'x86_64'` |
| `aapt2 dump permissions` | only the AndroidX-generated `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`; no INTERNET or storage permission |

APK `assets/` and `lib/` entries:

```
assets/ANDROIDSVG-NOTICE.txt              816
assets/APACHE-2.0.txt                   11357
assets/gnuplatz-sandbox.patch           25647
assets/GNUPLOT-COPYING.txt               1495
assets/GNUPLOT-MODIFICATIONS.md          3415
assets/THIRD_PARTY_NOTICES.md            2740
lib/arm64-v8a/libandroidx.graphics.path.so  10096
lib/arm64-v8a/libgnuplot.so               1044824
lib/x86_64/libandroidx.graphics.path.so     10760
lib/x86_64/libgnuplot.so                  1134224
```

## 7. Proof screenshots

Captured from the installed debug APK on the API 37 x86_64 emulator
(`Medium_Phone_API_37.0`, 1080 x 2400) and committed under `docs/proof/`:

| File | What it shows |
| --- | --- |
| `phase2-playground-light.png` | Light Playground after loading Damped oscillation: script-only editor, quick-key chips, Examples/Data/options toolbar, AI Write and theme toggles, Run and the five-tab bottom bar. |
| `phase2-playground-dark.png` | Same Playground in persisted dark theme with the navy editor surface. |
| `phase2-graph-2d.png` | Graph tab with Damped oscillation in Tall canvas, live range `x -10..10 · y -8..6`, zoom badge, Grid/Inspect/Reset/Save PNG toolbar, legend chips and metadata footer. |
| `phase2-graph-zoom-out.png` | Same graph after pressing Zoom out: gnuplot reran with `x -12.5..12.5 · y -9.75..7.75`, `0.8x` badge and a wider view. |
| `phase2-graph-3d.png` | 3D saddle surface in the Graph tab with x/y/z range label, grid toggle, legend chip and rotate/zoom hint. |
| `phase2-graph-3d-rotated.png` | Same 3D surface after a drag rotated `GPVAL_VIEW_ROT_X`/`ROT_Z` and reran gnuplot. |
| `phase2-graph-contour.png` | `set view map` contour map rendered in the Graph tab with 3D CONTOUR MAP metadata. |
| `phase2-graph-contour-pan.png` | Contour map after a drag panned its x range in 2D to `x -2.105..17.89`. |
| `phase2-graph-dark.png` | Graph tab in dark theme: navy terminal background, dark-safe teal/amber series, border and labels. |
| `phase2-examples.png` | Examples tab with category chips and example cards (title, summary, Open). |
| `phase2-syntax.png` | Syntax tab with category chips, monospace snippet cards and Insert buttons. |
| `phase2-library.png` | Library tab with a saved script card, updated timestamp, script preview, rename/delete icons and Open (captured before the top-bar theme icon was added). |
| `phase2-ai-write.png` | Offline AI Write sheet with prompt field, suggestion chips, closest bundled template preview and Use template. |
| `phase2-data-files.png` | Data files bottom sheet showing usage (`0 file(s) · 0 B of 2 MiB`), guidance and Add button. |
| `phase2-run-options.png` | Run options dialog with the four canvas presets and 3 s / 5 s / 10 s time limits. |
| `phase2-run-history.png` | Run history sheet showing successful runs with time, canvas, timeout, elapsed time and Restore. |

Manual proof flow on the emulator: ran Damped oscillation from Playground
(Run opened Graph in Tall 720 x 960 with `2D CARTESIAN · 2 series`), pressed
Zoom out and observed the range label change from `x -10..10 · y -8..6` to
`x -12.5..12.5 · y -9.75..7.75` with `0.8x` and a newly rendered SVG, panned the
graph in dark theme, toggled the persisted light/dark theme across Playground
and Graph, and opened the 3D saddle example, dragged to rotate and panned the
contour map example from `x -10..10` to `x -2.105..17.89`. Also opened the
offline AI Write, Data files, Run options, Run history and Syntax sheets.
The automated `EngineDemoFlowTest` separately re-verifies the full PNG export
path, and automated UI tests cover Grid/Inspect/Reset/double-tap.

## 8. Known limitations and deferred work

1. **Local-only.** No Firebase Auth/Firestore, backend/Cloud Run service,
   graph matching, learn panel, competitions or updater. Phases 3-6 remain
   unstarted.
2. **Run history is session-only.** It is in memory, capped at 20 entries and
   cleared with the process. SVGs are never retained in history.
3. **Run options are workspace/draft settings.** Saved library scripts persist
   only title, script and data files; opening one keeps the current run options
   and draft persists its options separately.
4. **Data files are entered/edited in-app.** Up to 2 MiB of text per script,
   validated by name; there is no device file import/export for data files.
5. **arm64-v8a was not executed.** Both native ABIs are unchanged from Phase 1
   and statically verified; only x86_64 ran on the API 37 emulator. Android 8.0
   (API 26) was not separately run; it is the declared minSdk.
6. **Release signing is not configured** and 32-bit ABIs are excluded.
7. **SVG is the only output terminal** and extra file writes are blocked by the
   sandbox; scripts requesting extra output files fail closed. The fit example
   demonstrates the supported `set fit nologfile` pattern.
8. **Graph navigation requires a single plot command.** Multiplot dashboards
   and scripts containing more than one `plot`/`splot` command render normally
   but keep the fitted static view with zoom/pan controls disabled; navigation
   also reruns the script within the same 5/10 s and log limits.
9. **No adversarial security audit.** The Phase 1 sandbox threat notes still
   apply. Server-side Cloud Run sandboxing remains deferred.
10. **Offline AI Write is template matching.** It selects among the 16 bundled
    engine-tested examples and does not generate arbitrary gnuplot or call a
    network service.

## 9. Phase 2 sign-off checklist

- [x] Syntax-highlighted script editor with coalescing undo/redo, error line,
      quick-key inserts and offline AI Write template sheet
- [x] 16 built-in examples in 6 categories; all run on the real engine
- [x] 29 syntax reference snippets in 7 categories; insert at cursor
- [x] Data-file add/edit/rename/delete with engine-matched validation
- [x] Per-run canvas presets and 3/5/10 s timeout options
- [x] Session run history with restore and dirty confirmation
- [x] Room-backed saved-script library: save, save-as, open, rename, delete
- [x] Draft autosave, flush on stop and restore into a fresh ViewModel
- [x] Dirty-change confirmations for example, library, new script and history
- [x] Live Graph tab: real range/view navigation for 2D, log, time, 3D, map
      contour, polar and parametric plots; reset, updating state and failure
      preservation
- [x] Zoom/pan preview, Grid On/Off, Inspect crosshair/readout, Reset,
      double-tap reset, zoom badge, legend chips, metadata footer, stale hint,
      warnings/errors and Save PNG export through SAF
- [x] Persisted dark/light theme toggle on all tabs with theme-aware gnuplot
      background/palette and preview surface
- [x] Phase 1 engine/sandbox/native hashes and 16 original engine tests
      preserved; native binaries/patch unchanged
- [x] Licences updated and packaged; no new network/storage permissions
- [x] JVM 65/65, instrumented 49/49, refreshed proof screenshots light/dark,
      Graph navigation and offline AI Write states
- [ ] arm64 execution on hardware / API 26 device run (not possible here)
- [ ] Firebase/backend, matching, competitions, updater (later phases)
