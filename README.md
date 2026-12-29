# GNUPLATZ

GNUPLATZ is an Android app for learning, practising and competing in gnuplot.
The project is being built in phases. **Phase 1 (the gnuplot engine) and Phase 2
(the Playground) are implemented in this repository. Phases 3-6 have not been
started yet.**

Phase 2 turns the Phase 1 engine demo into a complete offline script
playground: a syntax-highlighted editor with undo/redo, quick-insert keys, an
offline AI Write template helper, built-in examples and syntax reference,
data-file management with one-tap plotting, per-run canvas/time options, run
history, a Room-backed saved-script library, draft persistence, dirty-change
confirmations, and a separate Graph tab whose pan, zoom, 3D rotation, grid
toggle, crosshair inspect and PNG export all stay backed by real gnuplot runs.
A persisted dark/light mode toggle is available from every top bar, and graph
rendering is theme-aware.

| Light theme | Dark theme |
| --- | --- |
| ![Playground, light theme](docs/proof/phase2-playground-light.png) | ![Playground, dark theme](docs/proof/phase2-playground-dark.png) |

| Graph tab (2D) | Zoomed out - wider ranges re-rendered |
| --- | --- |
| ![Graph tab showing the damped oscillation with its live axis range](docs/proof/phase2-graph-2d.png) | ![Graph zoomed out to wider axis ranges](docs/proof/phase2-graph-zoom-out.png) |

| 3D surface rotated by dragging | Contour map panned in 2D |
| --- | --- |
| ![3D saddle surface rotated with a drag gesture](docs/proof/phase2-graph-3d-rotated.png) | ![Contour map panned to a new x range](docs/proof/phase2-graph-contour-pan.png) |

## What is in Phase 2

- **Playground tab:** a script-only monospace editor with gnuplot syntax
  colouring, error-line highlighting, line count, dirty/saved status, and
  coalescing undo/redo stack. Quick-key chips insert common commands at the
  cursor, and **AI Write** (offline template matching with no network) turns a
  short prompt into an engine-tested example script as one undo step. The
  toolbar opens Examples, Data files and Run options, and the Run button
  executes the script with the packaged engine and opens the Graph tab.
- **Examples:** 16 curated, ready-to-run scripts in six categories (Basics,
  Styling, Data, Math, 3D, Multiplot). Four examples include data files.
  Every example is executed on the real packaged engine by an instrumented
  test.
- **Syntax tab:** 29 reference cards in seven categories (Plotting, Styling,
  Axes & labels, Data, Math & stats, 3D, Layout). **Insert** adds the snippet at
  the editor cursor as one undo step and returns to the Playground.
- **Data files:** add, edit, rename and delete text data files with live UTF-8
  size accounting. Names and the 2 MiB total budget use the same rules as the
  engine; reserved names (`out.svg`, `script.gp`) and case-insensitive
  duplicates are rejected. Files are copied only into that run's private
  sandbox directory. Each file also has a **Plot** button that loads it as a
  safe `plot 'name'` script, runs it and opens the Graph tab.
- **Run options:** canvas presets Standard (800 x 600), Wide (1200 x 675),
  Square (800 x 800) and Tall (720 x 960, the default so fresh graphs fill the
  phone Graph tab), plus wall-clock limits of 3, 5 or 10 seconds. Memory, stack,
  output, log and data limits stay fixed at their Phase 1 values.
- **Run history:** the last 20 runs of the session, with success/failure,
  timestamp, canvas, timeout and outcome. Restoring reloads the script, data
  files and options (after a confirmation when the draft is dirty) without
  keeping the old SVG.
- **Library tab:** saved scripts and their data files stored locally in Room
  (`gnuplatz.db`). Open, rename (validated title) and delete with confirmation.
  Save writes back to the open library entry; Save as creates a new entry.
- **Draft persistence:** title, script, data files, run options, open library
  id, cursor and dirty baseline are written to private preferences after a
  short debounce and flushed when the activity stops, so process death does not
  lose unsaved work.
- **Dirty-change safeguards:** opening an example or saved script, starting a
  new script, or restoring history while the draft has unsaved edits asks for
  confirmation first.
- **Graph tab:** a dedicated vector graph view with real navigation driven by
  gnuplot, not a scaled screenshot. On 2D graphs, pinch, the +/− zoom buttons
  and drag panning compute new x/y ranges, rerun the script with overrides and
  fit the freshly rendered SVG to the viewport, so zooming out reveals more of
  the plot. Log axes scale in log space, time axes move in epoch seconds, and
  explicit `set xrange`/`yrange` or inline `plot [-3:3]` ranges are overridden
  for the navigation rerun. On 3D surfaces a drag rotates
  `GPVAL_VIEW_ROT_X`/`ROT_Z`, while pinch or +/− zoom the x/y/z volume;
  `set view map` contour graphs pan and zoom in 2D. Navigation reruns keep the
  previous graph visible while updating, never add run history entries, reject
  concurrent runs, and report failures without replacing the old graph.
  Multiplot and scripts with more than one plot command are non-navigable and
  keep the fitted static view with controls disabled.
  The panel's toolbar provides **Grid On/Off** (re-renders with theme-styled
  `set grid`/`unset grid`), **Inspect** (tap the graph for a crosshair and
  axis-aware x/y readout including log axes), **Reset** and **Save PNG**;
  double-tap also resets. A zoom-factor badge, live range label, series legend
  chips, metadata footer (`2D CARTESIAN · 2 series · 103 ms`) and an
  "Earlier run" stale hint keep the current view legible. PNG export uses
  Android's Storage Access Framework at
  1600 px wide with aspect ratio preserved (1600 x 1200 for the Standard 800 x
  600 canvas). Graph output re-renders in dark mode with a navy terminal
  background and dark-safe series/border/text colours; the theme choice is
  persisted in private preferences.
- **Themes:** light and dark Material 3 schemes with a top-bar toggle on every
  tab. The toggle directly switches dark/light and persists the choice; the
  Graph tab reruns gnuplot to match the selected theme.
- **Preserved Phase 1 guarantees:** the patched gnuplot 6.0.5 binaries and
  sandbox are unchanged. Scripts still run only from the extracted
  `nativeLibraryDir/libgnuplot.so` in a fresh private directory that is deleted
  afterwards; output is SVG-only and PNG is rasterised in-app with AndroidSVG.

## Repository layout

```
app/src/main/java/com/gnuplatz/
  app/          MainActivity, GnuplatzApplication
  engine/       AndroidGnuplotEngine, EngineMetadata, PlotScriptRewriter,
                EngineErrorMapper, EngineModels
  svg/          SvgRasterizer (AndroidSVG preview + PNG)
  data/         Room database/DAO/repository, DataFile rules + codec,
                draft store, RunOptions, ScriptTitleRules
  content/      BuiltInExamples (16), GnuplotReference (29),
                OfflineAiWriter, STARTER_SCRIPT
  ui/           GnuplatzApp (bottom tabs + Navigation Compose), theme
    playground/ PlaygroundScreen/Route, GraphScreen/Route,
                PlaygroundViewModel, GraphPreviewPane, GraphNavigator,
                PlotSeriesParser, AiWriteSheet, ScriptEditor, GnuplotSyntax,
                EditHistory, dialogs/sheets
    examples/   ExamplesScreen
    reference/  ReferenceScreen (Syntax tab)
    library/    LibraryScreen + LibraryViewModel
    components/ ZoomableSvg, ConfirmDialog
app/src/main/jniLibs/{arm64-v8a,x86_64}/libgnuplot.so   prebuilt engines
app/src/test/                                           JVM unit tests
app/src/androidTest/                                    device/emulator tests
native/
  build-gnuplot.py         direct NDK cross-compile script
  verify-elf.py            PIE / ABI / 16 KiB alignment / NEEDED checks
  gnuplot/config-android.h hand-audited gnuplot config
  gnuplot/patches/gnuplatz-sandbox.patch   full diff against gnuplot 6.0.5
scripts/build-native.ps1   fetch + verify + patch + build + verify (Windows)
scripts/build-native.sh    same for macOS/Linux
licenses/                  licence texts and third-party notices
docs/PHASE-1.md            engine verification record, hashes, test results
docs/PHASE-2.md            Playground verification record, test results, proof
docs/proof/                captured screenshots and exported PNG
```

## Requirements

- JDK 17 (project built with Temurin 17.0.21.1+2).
- Android SDK with platform 35 and build-tools 35; minimum app API is 26
  (Android 8.0).
- For rebuilding the native engine only: Android NDK r30
  (`30.0.16248370` was used), Python 3, `git`, and an NDK host toolchain.
  The prebuilt `libgnuplot.so` files are committed, so an ordinary app build
  does not need the NDK.
- An Android device or emulator for instrumented tests. Phases 1 and 2 were
  verified on an API 37 x86_64 emulator (`Medium_Phone_API_37.0`, 1080 x 2400).

No project-specific Gradle plugin or custom Gradle task is needed. KSP is used
only to generate the Room database code.

## Quick start

PowerShell (replace the paths with your own):

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-17"
$env:ANDROID_HOME = "D:\Android_sdk"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME

# Build the debug APK
.\gradlew.bat --no-daemon assembleDebug

# Install on a connected device/emulator
& "$env:ANDROID_HOME\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
```

On macOS/Linux use `./gradlew --no-daemon assembleDebug` and `adb install -r ...`.
The build produces `com.gnuplatz.app` version `0.2.0-phase2` (versionCode 2)
for `arm64-v8a` and `x86_64`.

## Using the playground

- **Write and run:** edit the script and press **Run**. Success or a typed
  engine error opens the **Graph** tab; the failing user script line is
  highlighted in the editor when you switch back, and warnings are listed in a
  dialog on the Graph tab.
- **Examples:** open the **Examples** tab or the Playground's **Examples**
  button. Choosing an example while the draft is dirty asks before replacing
  it.
- **Data files:** use **Data (n)** to add, edit, rename, delete or **Plot**
  attached text files; read them by name in gnuplot, for example
  `plot 'points.dat' using 1:2 with linespoints`.
- **Quick keys / AI Write:** tap a quick-key chip to insert a common command at
  the cursor. Tap the sparkle button (or Overflow > **AI Write (offline)**) and
  describe a graph; the offline helper picks the closest engine-tested template
  and loads it as an undoable script. No network or API key is used.
- **Run options:** change canvas size and time limit from the options button or
  the overflow menu. Options belong to the working draft, not to a saved
  library entry.
- **Save and library:** the Save icon saves a new script (asks for a title) or
  writes back to the open library entry. Overflow > **Save as...** always
  creates a new entry. The **Library** tab can open, rename and delete entries.
- **History and restore:** Overflow > **Run history** lists this session's runs.
  **Restore** loads the earlier script, data files and options after a dirty
  confirmation.
- **Graph:** open **Graph** to interact with the rendered graph. Pinch, drag
  and the +/− buttons change real gnuplot ranges or 3D view angles; the range
  label and zoom-factor badge under the graph show the current window. Use
  **Grid On/Off** to toggle theme-styled grid lines, **Inspect** to tap for a
  crosshair with x/y readout, and **Reset** (or double-tap) to restore the
  original view. Press **Save PNG** to save the graph at 1600 px wide through
  the system file picker. No storage permission is requested.
- **Theme:** tap the sun/moon icon in any top bar to switch dark/light. The
  choice persists across restarts, and the Graph tab reruns gnuplot in matching
  colours.

Draft autosave is local to the app's private storage. The saved-script library
is local-only; there is no account, sync or network code in Phase 2.

## Engine API, sandbox and PNG export

```kotlin
val engine: GnuplotEngine = AndroidGnuplotEngine(context)
val request = GnuplotRequest(
    script = "plot sin(x) title 'sine'",
    dataFiles = mapOf("points.dat" to "1 2\n2 4\n3 3\n".toByteArray()),
    limits = EngineLimits(timeoutMs = 5_000L, memoryBytes = 256L * 1024 * 1024),
)
when (val result = engine.run(request)) {
    is PlotResult.Success -> {
        // result.svg is the complete SVG; result.warnings lists gnuplot warnings.
    }
    is PlotResult.Failure -> {
        // result.error.kind, summary, detail, optional user script line, exit code.
    }
}
```

The engine prepends a fixed managed preamble (UTF-8, `set terminal svg ...`,
`set output 'out.svg'`, plus a theme-aware background, palette and text/border
colours when `darkTheme = true`) and appends a managed metadata epilogue and
`set output` so every run writes exactly `out.svg`. Graph metadata (plot box,
axis ranges, log/time state, 3D view angles and terminal geometry) is captured
through sentinel lines and stripped from warnings and error output. A
navigation run rewrites the script by inserting range/view/grid overrides on
the plot command line and removing conflicting inline ranges; the rewritten
script is re-validated against the 256 KiB limit. Script error line numbers are
mapped back to the caller's original script.

Default limits (`EngineLimits`): 5 s wall time, 256 MiB heap budget, 8 MiB
stack, 4 MiB SVG output, 32 KiB console log, 256 KiB script, 2 MiB total data
files, 800 x 600 SVG canvas (overridable by the Playground presets), 32 open
files. Invalid or oversized input is rejected before the process starts.

The Phase 1 sandbox is unchanged: a pre-`main()` native constructor applies
rlimits, a heap budget and a seccomp-BPF deny filter; link-wrapped
`fopen`/`tmpfile`/`popen`/`pclose`/`system` confine reads to the per-run
directory, allow writes only to `out.svg` and block shell access. The parent
enforces wall-clock time, log size and SVG size, validates the SVG root, and
fails closed on any `GNUPLATZ sandbox:` notice. The full security model and
threat notes are in [`docs/PHASE-1.md`](docs/PHASE-1.md).

Because extra output files are blocked by design, a script that asks gnuplot
to write another file (for example a fit log) fails closed. The included
least-squares example uses `set fit nologfile` so `fit` runs without writing
`fit.log`.

SVG preview and PNG export both use AndroidSVG 1.4. The Graph tab performs live
navigation by rerunning gnuplot with new ranges/view angles and fitting the new
SVG (AndroidSVG) to the viewport; drag/pinch transforms are only transient
feedback while the new render computes. **Save PNG** rasterises the displayed
SVG at 1600 px wide (aspect ratio preserved) and writes it through
`ActivityResultContracts.CreateDocument("image/png")`; the app writes only the
bytes it generated. The default 720 x 960 canvas exports at 1600 x 2133 (the
Standard 800 x 600 canvas exports at 1600 x 1200).

## Running the tests

```powershell
# JVM unit tests: 65 tests
.\gradlew.bat --no-daemon testDebugUnitTest

# Instrumented tests on a connected device/emulator: 49 tests
.\gradlew.bat --no-daemon connectedDebugAndroidTest

# Run one class only, for example the real-engine suite
.\gradlew.bat --no-daemon connectedDebugAndroidTest `
  "-Pandroid.testInstrumentationRunnerArguments.class=com.gnuplatz.engine.EngineInstrumentedTest"
```

JVM tests (65):

- `EngineErrorMapperTest` (13): typed engine errors, line-number mapping,
  warnings and sandbox notices.
- `EngineMetadataTest` (5): sentinel metadata parsing for 2D/3D/map views,
  log-axis detection, invalid input rejection and managed block stripping.
- `PlotScriptRewriterTest` (10): navigation analysis for all built-in examples,
  multiplot/multiple-plot rejection, same-line range/view override insertion,
  inline range stripping, semicolons, quotes/comments/continuations, grid
  state/override styling and exact number round-tripping.
- `PlaygroundLogicTest` (13): data-file name/size rules, UTF-8 budgets, JSON
  codec, run options to engine limits (including the Tall default), title
  validation, undo/redo coalescing, bounds and barriers,
  example/reference catalogue invariants.
- `GnuplotSyntaxTest` (6): comments, strings/escapes, numbers, commands,
  keywords/functions, token ordering and line spans.
- `GraphNavigatorTest` (12): linear and log-space 2D zoom, pixel-to-range pan
  and pinch mapping, letterboxed plot boxes, 3D volume zoom and rotation
  wrapping, map-view dispatch, invalid input guards, range labels, zoom factor
  and plot-kind labels, tap sampling and same-view detection.
- `PlotSeriesParserTest` (4): multiline plot continuations, quoted commas,
  explicit colours, `notitle`, fallback expression titles and plotless scripts.
- `OfflineAiWriterTest` (2): prompt routing to engine-tested bundled templates
  and validation of all suggestion chips.

Instrumented tests (49, on the API 37 x86_64 AVD):

- `EngineInstrumentedTest` (27): the 16-test Phase 1 engine and sandbox suite
  unchanged, plus real-engine metadata capture/stripping, explicit and inline
  2D range overrides, log/time/polar/parametric navigation, 3D surface
  rotation and zoom, contour-map 2D pan, dark-theme preamble output,
  multiplot/multi-command/plotless rejection and rewritten-script size limits.
- `PreviewUiTest` (5): live range labels, button callbacks, gesture capture,
  accepted and refused transform snap-back, reset-key re-render, disabled
  non-navigable controls, running/updating/stale states, 3D/map hints, grid
  toggle, inspect readout, legend chips and double-tap reset.
- `EngineDemoFlowTest` (1): open the damped-oscillation example, apply run
  options, run with the packaged engine, export PNG through DocumentsUI, read
  it back and verify a 1600 x 1200 PNG.
- `BuiltInExamplesInstrumentedTest` (1): runs all 16 built-in examples on the
  real engine and checks valid SVG and run-directory cleanup.
- `ScriptRepositoryInstrumentedTest` (1): Room create/update/rename/delete and
  observe ordering round-trip.
- `PlaygroundViewModelInstrumentedTest` (3): edit/undo/redo, snippet insert,
  data-file validation, run options and run, stale preview, save-as, history
  restore, draft persistence and restore; live navigation reruns without
  history entries, preserved baseline metadata, reset restoring the initial
  view, concurrent navigation rejection and failure keeping the old graph.
- `PlaygroundUiFlowTest` (10): save/rename/open/delete through the Library tab,
  add/edit/run with a data file, data-file Plot button, dirty confirmation
  before opening an example, run history restore, syntax snippet insertion,
  quick keys, offline AI Write, persisted theme toggle, Graph tab zoom-out/
  gestures/reset with real re-renders, and disabled controls for a
  non-navigable script.
- `ThemeInstrumentedTest` (1): toggle switches mode and persists across
  controller re-creation.

Instrumented tests clean up run directories, exported files, saved test
scripts and draft preferences. On Android 17 the suite uses AndroidX Test 1.7.0
/ Espresso 3.7.0 / UiAutomator 2.4.1 because Espresso 3.6.x crashes with
`NoSuchMethodException: InputManager.getInstance`.

## Rebuilding the native engine

Phase 2 did not change the native engine. The scripts remain available for
reproducibility:

```powershell
# Windows (downloads the tarball only if third_party\gnuplot-6.0.5.tar.gz is missing)
.\scripts\build-native.ps1
```

```bash
# macOS / Linux
./scripts/build-native.sh
```

Expected hashes:

```
[ok] arm64-v8a: ... sha256 e61b19d841a62f175269ac17750932c7ec16e255ca22cc4b68b690f454304355, 1044824 bytes
[ok] x86_64:    ... sha256 e4288d793f5c71c28cc0fdbf0a20a50c25c61e71962a3c487f94a1c3a3bcdaec, 1134224 bytes
```

Set `ANDROID_NDK_HOME` (or install the NDK under `ANDROID_HOME/ndk`) to select
the NDK. After rebuilding `libgnuplot.so`, rebuild and reinstall the APK.

## Licences

See [`licenses/THIRD_PARTY_NOTICES.md`](licenses/THIRD_PARTY_NOTICES.md) and
[`licenses/GNUPLOT-MODIFICATIONS.md`](licenses/GNUPLOT-MODIFICATIONS.md). The
licence texts and gnuplot source patch are packaged into the APK under
`assets/`. gnuplot 6.0.5 is modified; the full corresponding source patch is
[`native/gnuplot/patches/gnuplatz-sandbox.patch`](native/gnuplot/patches/gnuplatz-sandbox.patch).
Room and Navigation Compose are used under Apache License 2.0.

## Phase 2 verification and current limitations

The complete record is in [`docs/PHASE-2.md`](docs/PHASE-2.md). Summary:

- 65/65 JVM tests and 49/49 instrumented tests pass on the API 37 x86_64
  emulator.
- The native engines are unchanged from Phase 1, pass the ELF verification and
  still pass all 16 original engine/sandbox tests alongside 11 real-engine graph
  metadata/navigation/theme tests.
- The debug APK contains both engine ABIs, the licence/patch assets and the
  Room/Navigation libraries, with no network or storage permissions.
- Graph navigation reruns gnuplot in the same sandbox and does not add run
  history entries. It requires a single `plot`/`splot` command; multiplot and
  multiple-plot-command scripts remain viewable with navigation disabled.
- **Offline AI Write:** template matching over the bundled examples only; it is
  not a generative model and sends nothing over the network.
- **Local only:** accounts, Firebase Auth/Firestore, backend/Cloud Run, graph
  matching + learn panel, competitions and the updater are later phases and
  are not implemented.
- **Session-only history:** run history is kept in memory for the current
  session (maximum 20 runs) and never stores SVG output. Drafts persist across
  process death, but saved scripts store only title, script and data files, not
  run options.
- **Not executed on arm64 hardware/16 KiB devices.** `arm64-v8a` is compiled,
  reproducible from the clean patched tree and statically verified; only
  `x86_64` was run on the emulator. Android 8.0 (API 26) was not separately
  tested.
- **Release signing is not configured.** Phase 2 is verified with debug builds.
- **32-bit ABIs are not supported.** Gradle filters packaging to `arm64-v8a`
  and `x86_64`.
- **SVG is the only output terminal,** and extra file writes are blocked by the
  sandbox; PNG is produced by rasterising the SVG in the app.
- **No adversarial security audit** and **server-side Cloud Run sandbox
  deferred**, as recorded in Phase 1.
