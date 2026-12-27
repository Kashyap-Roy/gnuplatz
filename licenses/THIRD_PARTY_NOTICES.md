# Third-party notices for GNUPLATZ

This file lists the third-party software included in, or used to build and
test, GNUPLATZ Phase 2. The licence texts in this folder are packaged into the
APK under `assets/` together with `gnuplatz-sandbox.patch`.

## Included in the GNUPLATZ Android APK

| Component | Version | Licence | Notes |
| --- | --- | --- | --- |
| gnuplot | 6.0.5, modified as `GNUPLATZ sandbox build 2` | gnuplot licence (see `GNUPLOT-COPYING.txt`) | Cross-compiled as `libgnuplot.so`. Source modifications are in `gnuplatz-sandbox.patch`; see `GNUPLOT-MODIFICATIONS.md`. Contact for the modified version: https://github.com/Kashyap-Roy/gnuplatz |
| AndroidSVG | 1.4 (`com.caverock:androidsvg-aar`) | Apache License 2.0 | See `ANDROIDSVG-NOTICE.txt` and `APACHE-2.0.txt` |
| AndroidX libraries (Core KTX, Activity, Lifecycle, Compose UI/Foundation/Material 3/Material Icons, Navigation Compose, Room runtime/ktx) | as resolved by Gradle | Apache License 2.0 | Copyright The Android Open Source Project. Room provides the on-device script library; Navigation Compose provides tab navigation. |
| Kotlin standard library and kotlinx.coroutines | as resolved by Gradle (Kotlin 2.0.21, coroutines 1.9.0) | Apache License 2.0 | Copyright JetBrains s.r.o. and contributors |

## Used for building and testing only (not part of the distributed app)

| Component | Licence |
| --- | --- |
| Android Gradle Plugin, Gradle | Apache License 2.0 |
| Kotlin Symbol Processing (KSP) plugin and Room compiler | Apache License 2.0 |
| Android NDK LLVM toolchain | Apache License 2.0 with LLVM exceptions; compiler-rt and libc++ under their respective permissive licences |
| JUnit 4 | Eclipse Public License 1.0 |
| Hamcrest | BSD 3-Clause |
| AndroidX Test, Espresso, UiAutomator | Apache License 2.0 |
| kotlinx-coroutines-test | Apache License 2.0 |
| org.json (JVM unit tests only) | JSON License |

## gnuplot source and licence

gnuplot 6.0.5 is copyright 1986-1993, 1998, 2004 Thomas Williams and Colin
Kelley, with later contributions listed in the gnuplot source tree. Its
permission notice is reproduced verbatim in `GNUPLOT-COPYING.txt`.

GNUPLATZ distributes the modifications as a patch to the released 6.0.5
source, adds a special version identification (`GNUPLATZ sandbox build 2`),
names the primary contact for the modified version and retains gnuplot's
original copyright and contact information. The patch is included both in
the repository (`native/gnuplot/patches/gnuplatz-sandbox.patch`) and inside
the APK (`assets/gnuplatz-sandbox.patch`).

## AndroidX and Kotlin

The AndroidX and Kotlin components are used under the Apache License 2.0,
reproduced in `APACHE-2.0.txt`. No modifications are made to those libraries.
