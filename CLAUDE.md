# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Overview

Android library (Kotlin + C++/JNI) with a single entry point, `PeakCount.peakCount(values, substractAlpha, emaAlpha): Int`. It detrends and smooths a 1-D signal with two EMAs, then counts peaks using a C++ port of `scipy.signal.find_peaks`. The algorithm comes from `respiration_detect_time_domain_cpp`, per the POM description. It is published as `com.algorigo.library:peakcount` via `maven-publish` + `signing`. The version is `versionStr` in `peakcount/build.gradle` (currently 1.0.0). Root project name is `PeakCountApp`. The `app` module is an untouched template that does **not** depend on `:peakcount`, so the repo has no in-repo caller.

## Build & test

```bash
./gradlew build                                  # what CI runs
./gradlew :peakcount:assembleRelease             # must run before publish (see below)
./gradlew :peakcount:lintDebug
./gradlew :peakcount:connectedDebugAndroidTest   # needs a device
./gradlew :peakcount:testDebugUnitTest --tests "com.algorigo.peakcount.ExampleUnitTest"
./gradlew :peakcount:publish
```

Only template example tests exist. JVM unit tests cannot load `libpeakcount.so`, so real tests must be instrumented.

Toolchain: AGP 7.2.1 (plugins DSL in the root `build.gradle`), Gradle 7.3.3, Kotlin 1.7.10, Java/JVM target 11, compileSdk/targetSdk 32, minSdk 22. CMake **3.18.1** must be installed through the SDK Manager, and the NDK version is not pinned. Repositories are declared only in `settings.gradle` (`FAIL_ON_PROJECT_REPOS`, google + mavenCentral).

**Required Gradle properties** (in `~/.gradle/gradle.properties`; CI downloads it from `$GRADLE_PROPERTY_PATH`):
- `NEXUS_SNAPSHOT_REPOSITORY_URL`, or `NEXUS_REPOSITORY_URL` when the branch name contains `master`. The `publishing` block reads it at configuration time, so every build fails without it.
- `nexusUsername`, `nexusPassword`, and the signing plugin's `signing.*` properties are needed only for `publish`. CI writes the keyring to `peakcount/secret-keys.gpg`, which is **not** gitignored.

**Publishing quirks:** `version` is `<versionStr>-<user.name>-SNAPSHOT` unless the branch name contains `master`. The publication attaches `build/outputs/aar/peakcount-release.aar` by path, so `publish` does not build it and the POM lists no dependencies. CI publishes from `master`, `release/*`, and `hotfix/*`.

## JNI layout and pipeline

```
peakcount/src/main/java/com/algorigo/peakcount/PeakCount.kt   companion: loadLibrary("peakcount"), @JvmStatic external peakCount
peakcount/src/main/cpp/peakcount.cpp   Java_com_algorigo_peakcount_PeakCount_peakCount
peakcount/src/main/cpp/signalgo.{h,cc} ema, subtract_ema, find_peaks, get_peaks_count
```

`peakcount.cpp` unboxes the `List<Double>` element by element through JNI (`List.get` + `Double.doubleValue`). It then runs:
1. `subtract_ema(x, substractAlpha)`, which gives `x - EMA(x)` (baseline removal).
2. `ema(..., emaAlpha)`, which smooths the result. Both EMAs are `y = (1-α)·y + α·x`, seeded with the first sample.
3. `get_peaks_count`, which applies `find_peaks` and returns the count.

`find_peaks` ports scipy v1.7.1's `_local_maxima_1d`, `_peak_prominences`, and `_peak_widths`. In each, a negative bound means "unbounded".

**The detection thresholds are hardcoded** as default arguments of `get_peaks_count` in `signalgo.h`:

| prominence | width | wlen | rel_height |
|---|---|---|---|
| min 75.0, no max | 15 to 250 samples | 250 | 0.5 |

They are in raw amplitude units (after filtering) and in samples. So results depend on the input's scale and sample rate, and Kotlin cannot change them. To expose them, extend the JNI signature, or pass them explicitly in `peakcount.cpp`.

## Gotchas

- **An empty list crashes natively.** `subtract_ema` reads `src[0]` without a size check. Guard before calling.
- The commented-out "preprocess" block in `get_peaks_count` (alphas 0.01 / 0.05) is the reference pipeline. The JNI path already does that filtering with the caller's alphas, so uncommenting it would filter twice.
- The Kotlin parameter is spelled `substractAlpha`, while C++ uses `subtractAlpha`. Renaming the Kotlin parameter breaks callers that use named arguments.
- JNI is bound by symbol name. Renaming the package, `PeakCount`, or `peakCount` breaks linkage.
- Calls are synchronous on the caller's thread.
- `signalgo.*` used to be a git submodule. It was vendored in commit `d27bce0`, so `.gitmodules` is empty and CI's `git submodule update --init` step does nothing. Upstream fixes must be copied in by hand.
- The library declares `appcompat` and `material` dependencies that its code does not use.

## Conventions

- Git-flow: `master`, `develop`, `feature/*`, `release/X.Y.Z`. A release bumps `versionStr` in `peakcount/build.gradle` and `versionName` in `app/build.gradle`, with the commit message `version name 수정`.
