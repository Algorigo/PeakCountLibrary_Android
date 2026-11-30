# AGENTS.md

Android library (Kotlin + C++/JNI) published as `com.algorigo.library:peakcount`. `PeakCount.peakCount` removes the baseline with one EMA, smooths with a second EMA, and counts the peaks that meet a `PeakCriteria`, using a C++ port of scipy v1.7.1 `find_peaks`. The `app` module is a sample that calls the library.

Bare `.kt` file names below are in `peakcount/src/main/java/com/algorigo/peakcount/`; bare `.cpp`, `.cc` and `.h` file names are in `peakcount/src/main/cpp/`. Other paths are relative to the repository root.

## Verify

- Every Gradle invocation fails at configuration time unless `~/.gradle/gradle.properties` defines `NEXUS_SNAPSHOT_REPOSITORY_URL`, or `NEXUS_REPOSITORY_URL` when the branch name contains `master`; the `publishing` block in `peakcount/build.gradle` reads it directly. Never put these values in the repository.
- Gradle also needs the SDK location (`sdk.dir` in the gitignored `local.properties`, or `ANDROID_HOME`) and JDK 17 or newer to run AGP and Gradle. The bytecode target stays Java 11.
- `PeakCriteria` or other pure-Kotlin logic: `./gradlew :peakcount:testDebugUnitTest --tests "com.algorigo.peakcount.PeakCriteriaTest"`. JVM tests cannot load `libpeakcount.so`, so a pass says nothing about native counting.
- Native code, the JNI binding, or anything that can change a count: `./gradlew :peakcount:connectedDebugAndroidTest` (needs a device or emulator). `PeakCountTest` holds expected counts produced by the original native path. Without a device, `./gradlew :peakcount:assembleDebug` proves only that it compiles.
- CI (CircleCI, Linux image) runs `./gradlew build` on `master`, `develop`, `feature/*`, `release/*` and `hotfix/*`. At the current commit `./gradlew build` passes locally with no compiler warnings. Lint reports nothing for `peakcount`; `app` has standing template-resource warnings (`ObsoleteSdkInt`, `MonochromeLauncherIcon`). Any other warning or lint issue comes from the change.
- Changes to the `publishing` block in `peakcount/build.gradle`: `./gradlew :peakcount:generatePomFileForMavenJavaPublication`, then read `peakcount/build/publications/mavenJava/pom-default.xml`. It neither signs nor uploads.
- Toolchain pins and CI move together: `ndkVersion` (both modules), the CMake `version` in `peakcount/build.gradle` and `compileSdk` match what the CircleCI image in `.circleci/config.yml` preinstalls. Bumping a pin means checking or bumping that image in the same change.

## Contracts

- Native call signature: `NativePeakCounter.countPeaks`, `Java_com_algorigo_peakcount_NativePeakCounter_countPeaks` in `peakcount.cpp`, the call in `PeakCount.kt`, and `peakcount::PeakCriteria` in `peak_pipeline.h` change together. A `null` bound in Kotlin crosses JNI as a negative value, signalgo's "unbounded".
- Renaming `NativePeakCounter` or `countPeaks`: JNI binds by name, so a rename breaks at runtime, not at compile time. Rename the C++ symbol and update `peakcount/consumer-rules.pro`, which keeps those names under consumer R8.
- New native source files go into `peakcount/src/main/cpp/CMakeLists.txt`.
- Detection thresholds: the defaults are the `PeakCriteria` constructor defaults (`PeakCriteria.DEFAULT`). The default arguments of `signalgo::get_peaks_count` in `signalgo.h` are dead code, since the JNI path calls `peakcount::count_peaks`; editing them changes nothing. Changing a `PeakCriteria` default changes published behavior: update `PeakCriteriaTest`, the expected counts in `PeakCountTest`, and the criteria table in `README.md` in the same change.
- Filtering must stay bit-identical to the reference: `peakcount::detrend_and_smooth` reproduces `signalgo::subtract_ema` followed by `signalgo::ema` with the same operand order, and the `List` overload's `toSamples` keeps the original call order and exception messages. Read `docs/performance.md` before changing either; it holds the equivalence argument. The harness behind its measurements is not in the repository.
- Public API: `peakCount(List<Double>?, substractAlpha, emaAlpha)` keeps the nullable parameter on purpose, so Java callers passing `null` still get `IllegalArgumentException("List must not be null")`, and its JVM signature stays `(Ljava/util/List;DD)I`. The `substractAlpha` spelling stays; renaming it breaks callers that use named arguments. Empty input returns 0; a null element throws `IllegalArgumentException`; C++ exceptions surface as `RuntimeException`.
- Kotlin: AGP compiles Kotlin itself (built-in Kotlin), so do not apply `org.jetbrains.kotlin.android`; the Kotlin Gradle plugin version is the `classpath` entry in the root `build.gradle`.
- Published Kotlin level: the `kotlin` block in `peakcount/build.gradle` pins the published API/language version and `coreLibrariesVersion` below the compiler so older Kotlin consumers can use the AAR. Do not raise them to make new code compile; that narrows the supported consumers and needs the user's decision.
- `signalgo.*` is vendored from the `respiration_detect_time_domain_cpp` repository. It was once a submodule: `.gitmodules` is empty and CI's `git submodule update --init` step does nothing. Upstream fixes are copied in by hand, and a re-copy must keep the local `const` reference parameters of `_local_maxima_1d`, `_peak_prominences` and `_peak_widths` in `signalgo.cc`.

## Publishing and release

- Do not run `./gradlew publish` unless asked: it uploads to the Nexus repository and needs `nexusUsername`, `nexusPassword` and `signing.*` properties.
- The publication comes from `components.release` (`singleVariant("release")`) and is registered in `afterEvaluate`, because AGP creates that component there. `publish` builds the release AAR itself.
- `version` is `<versionStr>-<user.name>-SNAPSHOT` unless the branch name contains `master`. CI deploys from `master`, `release/*` and `hotfix/*`.
- CI writes the signing keyring to `peakcount/secret-keys.gpg`, which is not gitignored; never commit it.
- Branches follow git-flow (`master`, `develop`, `feature/*`, `release/X.Y.Z`, `hotfix/*`). Only a release commit bumps the version: `versionStr` in `peakcount/build.gradle` and `versionName` in `app/build.gradle` move together, with the commit message `version name 수정`.
