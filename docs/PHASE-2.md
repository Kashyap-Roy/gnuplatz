# Phase 2 verification record - Playground

Date: 2026-12-27
Scope: Phase 2 only (the offline script playground on top of the Phase 1
engine). Phases 3-6 are not started.

This file records what Phase 2 delivers, the build and test commands, the
automated test results, the proof screenshots and the checks that could not be
performed in this environment.

## 1. Delivered features

| Area | Implementation |
| --- | --- |
| App shell | `ui/GnuplatzApp.kt`: Material 3 bottom navigation with Playground, Examples, Library and Syntax tabs; Navigation Compose `NavHost`; activity-scoped shared `PlaygroundViewModel`; IME padding kept for the editor. |
| Script editor | `ui/playground/ScriptEditor.kt` + `GnuplotSyntax.kt`: monospace `BasicTextField`, pure-Kotlin tokenizer for comments, strings, numbers, commands, keywords and function calls, identity offset mapping, compiler-error line background. |
| Undo / redo | `ui/playground/EditHistory.kt`: bounded (100 entries) undo/redo stack that coalesces typing bursts inside an 800 ms window; snippet insertion, history restore and load actions create barriers. |
| Examples | `content/BuiltInExamples.kt` + `ui/examples/ExamplesScreen.kt`: 16 scripts in 6 categories. Four data examples carry attached data files. Opening while dirty requires confirmation. |
| Syntax reference | `content/GnuplotReference.kt` + `ui/reference/ReferenceScreen.kt`: 29 snippets in 7 categories; Insert adds the checked text at the cursor as one undo step and returns to Playground. |
| Data files | `data/DataFile.kt`, `PlaygroundDialogs.kt`, `PlaygroundViewModel.kt`: add, edit, rename and delete text files; live UTF-8 byte accounting; 64-character ASCII name rule; reserved names `out.svg`/`script.gp`; case-insensitive duplicates; 2 MiB total budget; files are sent to the engine as per-run data. |
| Run options | `data/PlaygroundDraft.kt` + `PlaygroundDialogs.kt`: canvas presets Standard 800 x 600, Wide 1200 x 675, Square 800 x 800, Tall 720 x 960; timeout 3, 5 or 10 s. Memory (256 MiB), stack (8 MiB), SVG output (4 MiB), console (32 KiB) and data (2 MiB) limits remain fixed. |
| Run history | `PlaygroundViewModel.kt` + `RunHistorySheet`: last 20 runs for the current session with title, time, canvas, timeout, success/failure and outcome. No SVG is retained. Restore puts script, data files and options back after dirty confirmation. |
| Saved-script library | `data/ScriptEntity.kt`, `ScriptDao.kt`, `GnuplatzDatabase.kt`, `ScriptRepository.kt`, `ui/library/*`: Room v1 database `gnuplatz.db`, flow-ordered by `updatedAt DESC, id DESC`; save, save-as, open, rename and delete with confirmation. |
| Dirty state and guards | `PlaygroundUiState.isDirty` compares title, script and data files against the loaded/saved baseline. Confirmations guard New script, opening an example, opening a library script and restoring run history. |
| Draft persistence | `data/PlaygroundDraft.kt` + `PlaygroundViewModel.kt`: SharedPreferences draft (`gnuplatz_playground_draft`) stores title, script, data files, run options, open script id, cursor and baseline; saved after a 250 ms debounce, immediately on loads/saves, flushed on lifecycle `ON_STOP` and cleared ViewModel. |
| Preview and export | `ui/playground/GraphPreviewPane.kt` reuses `ZoomableSvg` and `SvgRasterizer`: pinch zoom 1x-8x, pan, reset, stale badge, warnings dialog, typed errors with expandable raw output, PNG export at 1600 px through `CreateDocument("image/png")`. |
| Themes / layouts | Light and dark Material 3 themes; phones use stacked editor/preview weights and widths >= 840 dp use a two-column editor/preview layout. |

## 2. State and data flow

- `PlaygroundUiState` in `PlaygroundViewModel.kt` is the single source of truth
  for the working draft: title, script, data files, options, open library id,
  selection, baseline, running flag, last run snapshot, history and undo/redo
  flags. `isDirty` and `previewIsStale` are derived from it.
- A run captures an immutable `RunSnapshot` (script, data files, options) before
  launching `AndroidGnuplotEngine.run` on `viewModelScope`. The preview becomes
  stale when the editor no longer matches the snapshot; the previous result
  stays visible with an "Earlier run" badge instead of disappearing.
- `RunHistoryEntry` stores the same inputs plus success/outcome, never the SVG.
- Data-file names and total UTF-8 size are validated in the ViewModel before
  state changes, again before running, and again by the engine. The draft
  codec tolerates malformed stored JSON by falling back to an empty list.
- `LibraryViewModel` owns the Room repository flow and rename/delete actions;
  the library is local-only and has no network code.

## 3. Phase 1 engine and security preservation

Phase 2 did not modify the engine, native sources, patch, or native binaries.

| Item | Value |
| --- | --- |
| `native/gnuplot/patches/gnuplatz-sandbox.patch` | `bf16fcc9fc70892b78f81313cae3d9f41ac0ad16fbfe239d72cc13ba753c32c`, 25,647 bytes |
| `app/src/main/jniLibs/arm64-v8a/libgnuplot.so` | `e61b19d841a62f175269ac17750932c7ec16e255ca22cc4b68b690f454304355`, 1,044,824 bytes |
| `app/src/main/jniLibs/x86_64/libgnuplot.so` | `e4288d793f5c71c28cc0fdbf0a20a50c25c61e71962a3c487f94a1c3a3bcdaec`, 1,134,224 bytes |

`python native\verify-elf.py` still reports both files as ELF64 PIE with three
LOAD segments aligned to `0x4000` and `NEEDED` only `libc.so`, `libdl.so`,
`libm.so`. All 16 `EngineInstrumentedTest` cases pass unchanged.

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

### JVM unit tests - 32/32 passed

`app/build/test-results/testDebugUnitTest/` reports:

| Class | Tests | Result |
| --- | --- | --- |
| `com.gnuplatz.engine.EngineErrorMapperTest` | 13 | 0 failures, 0 errors |
| `com.gnuplatz.playground.GnuplotSyntaxTest` | 6 | 0 failures, 0 errors |
| `com.gnuplatz.playground.PlaygroundLogicTest` | 13 | 0 failures, 0 errors |

`PlaygroundLogicTest` covers data-file name rules and reserved/case-insensitive
collisions, UTF-8 byte totals and the 2 MiB boundary, JSON round-trip and
malformed input, byte formatting, all canvas/timeout presets and invalid stored
values, title validation, undo coalescing/redo/bounds/barriers, the fit-example
guard and catalogue invariants for all examples and reference snippets.

### Instrumented tests - 26/26 passed

`app/build/outputs/androidTest-results/connected/debug/` for the final run
reports `tests=26 failures=0 errors=0 skipped=0` on the API 37 x86_64 AVD.

| Class | Tests | What it verifies |
| --- | --- | --- |
| `EngineInstrumentedTest` | 16 | Unchanged Phase 1 engine/sandbox suite: real SVG, error lines, limits, isolation, shell/file blocking, SVG-only and version metadata. |
| `PreviewUiTest` | 1 | Compose pinch zoom (160 -> 480 px), pan changes rendered pixels, reset returns to 1.0x. |
| `EngineDemoFlowTest` | 1 | Opens Damped oscillation from the Examples tab, pins Standard/5 s options, runs with the real engine, exports through DocumentsUI, reads back a 1600 x 1200 PNG. |
| `BuiltInExamplesInstrumentedTest` | 1 | Runs every one of the 16 examples through `AndroidGnuplotEngine`, validates SVG root/size via AndroidSVG and asserts no run directories leak. |
| `ScriptRepositoryInstrumentedTest` | 1 | In-memory Room round-trip for create, update, rename, delete, missing-id failures and newest-first observation. |
| `PlaygroundViewModelInstrumentedTest` | 1 | Fresh-draft seed, typing undo/redo, snippet insert barrier, data-file validation/rename/size limit, run with data file and Square/3 s options, stale preview, save-as in Room, history restore plus undo, draft flush and restore into a fresh ViewModel. |
| `PlaygroundUiFlowTest` | 5 | Save/rename/open/delete via Library; add/edit data file then run; dirty confirmation before opening an example; run history restore; Syntax category filter and snippet insertion at the cursor. |

Instrumented tests clean up their run directories, exported Downloads file,
saved test scripts and draft preferences. Test scripts use unique titles where
needed so repeated runs on the same emulator stay independent.

## 6. APK verification

Final recorded debug artifact after the licence/documentation edits and test
run:

| Item | Value |
| --- | --- |
| APK | `app/build/outputs/apk/debug/app-debug.apk` |
| SHA-256 | `7d543c4187c76f0febd739138548d3d10a3d8e6f871d409302acc1488d238dee` |
| Size | 18,546,011 bytes |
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
| `phase2-playground-light.png` | Light Playground after running Damped oscillation: syntax-coloured script, compact Examples/Data/options toolbar, Run, zoomed preview controls, 1.0x badge, reset and PNG, sandbox limits line. |
| `phase2-playground-dark.png` | Same rendered preview in dark theme (background RGB 16, 21, 18). |
| `phase2-examples.png` | Examples tab with category chips and example cards (title, summary, Open). |
| `phase2-syntax.png` | Syntax tab with category chips, monospace snippet cards and Insert buttons. |
| `phase2-library.png` | Library tab with a saved script card, updated timestamp, script preview, rename/delete icons and Open. |
| `phase2-data-files.png` | Data files bottom sheet showing usage (`0 B of 2 MiB`), guidance and Add button. |
| `phase2-run-options.png` | Run options dialog with the four canvas presets and 3 s / 5 s / 10 s time limits. |
| `phase2-run-history.png` | Run history sheet showing a successful run with time, canvas, timeout, elapsed time and Restore. |

Manual proof flow on the emulator also saved "Damped oscillation" through the
Playground Save dialog, confirmed it appeared in Library, and opened the Data,
Run options and Run history sheets. The automated `EngineDemoFlowTest`
separately re-verifies the full PNG export path.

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
8. **No adversarial security audit.** The Phase 1 sandbox threat notes still
   apply. Server-side Cloud Run sandboxing remains deferred.

## 9. Phase 2 sign-off checklist

- [x] Syntax-highlighted script editor with coalescing undo/redo and error line
- [x] 16 built-in examples in 6 categories; all run on the real engine
- [x] 29 syntax reference snippets in 7 categories; insert at cursor
- [x] Data-file add/edit/rename/delete with engine-matched validation
- [x] Per-run canvas presets and 3/5/10 s timeout options
- [x] Session run history with restore and dirty confirmation
- [x] Room-backed saved-script library: save, save-as, open, rename, delete
- [x] Draft autosave, flush on stop and restore into a fresh ViewModel
- [x] Dirty-change confirmations for example, library, new script and history
- [x] Zoom/pan preview, stale badge, warnings/errors and PNG export through SAF
- [x] Phase 1 engine/sandbox/native hashes and 16 engine tests preserved
- [x] Licences updated and packaged; no new network/storage permissions
- [x] JVM 32/32, instrumented 26/26, proof screenshots light/dark and feature UI
- [ ] arm64 execution on hardware / API 26 device run (not possible here)
- [ ] Firebase/backend, matching, competitions, updater (later phases)
