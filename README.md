# PeakCountLibrary_Android

1차원 신호에서 피크(봉우리) 개수를 세는 Android 라이브러리입니다. 연산은 C++(JNI)로 하며, 순서는 다음과 같습니다.

1. EMA를 빼서 기저선을 제거합니다.
2. EMA로 신호를 평활화합니다.
3. `scipy.signal.find_peaks`를 이식한 코드로 피크를 찾고 개수를 반환합니다.

원본 알고리즘은 `respiration_detect_time_domain_cpp`(호흡 검출)입니다.

- 배포 아티팩트: `com.algorigo.library:peakcount` (버전은 `peakcount/build.gradle`의 `versionStr`, 현재 `1.0.0`)
- 언어/스택: Kotlin + C++ (NDK, CMake)
- 최소 Android 버전: 6.0 (API 23). 사용하는 AndroidX(core 1.18+, appcompat 1.8, material 1.14)의 하한입니다.
- 루트 프로젝트 이름: `PeakCountApp`

## 빌드

### 요구 사항

- JDK 17 이상 (Gradle 9.9.3과 AGP 9.5.3의 실행 조건. 바이트코드 타깃은 Java 11입니다)
- Android SDK 37 (`compileSdk`, 두 모듈 모두)
- NDK `30.0.16248370`과 CMake `4.1.2`. 두 버전은 `build.gradle`에 고정되어 있고, SDK 라이선스에 동의한 환경이면 첫 빌드에서 AGP가 자동으로 설치합니다.

### Gradle 속성

`~/.gradle/gradle.properties`에 설정하세요. 저장소에 커밋하지 마세요.

```properties
# 배포 저장소. 없으면 일반 빌드도 Gradle 설정 단계에서 실패합니다.
NEXUS_SNAPSHOT_REPOSITORY_URL=...   # master가 아닌 브랜치
NEXUS_REPOSITORY_URL=...            # 브랜치 이름에 master가 들어간 경우

# publish 할 때만 필요
nexusUsername=...
nexusPassword=...
# GPG 서명용 signing.* 속성 (Gradle signing 플러그인)
```

### 명령어

```bash
./gradlew build                                  # CI와 동일
./gradlew :peakcount:lintDebug
./gradlew :peakcount:connectedDebugAndroidTest   # 기기 필요
```

`peakcount/src/test`의 `PeakCriteriaTest`는 JVM에서 실행됩니다. 네이티브 동작을 검증하는 `PeakCountTest`는 `androidTest`에 있으므로 기기나 에뮬레이터가 필요합니다. `app` 모듈은 `:peakcount`를 사용하는 샘플 앱입니다.

## 의존성 추가

```groovy
repositories {
    maven { url NEXUS_REPOSITORY_URL }   // 릴리스 버전을 배포하는 저장소
}

dependencies {
    implementation 'com.algorigo.library:peakcount:1.0.0'
}
```

## 사용 방법

```kotlin
val samples: DoubleArray = buffer.toDoubleArray()

val count: Int = PeakCount.peakCount(
    samples,
    0.01,   // substractAlpha: 기저선 제거용 EMA 계수
    0.05,   // emaAlpha: 평활화용 EMA 계수
)

// 판정 기준을 바꿀 때
val strict = PeakCount.peakCount(samples, 0.01, 0.05, PeakCriteria(minProminence = 150.0))
```

위 계수(0.01 / 0.05)는 `signalgo.cc`에 주석으로 남아 있는 원본 전처리 값입니다. 데이터에 맞게 조정하세요.

`PeakCriteria`와 `DoubleArray`·판정 기준 오버로드는 `1.0.0` 다음 릴리스부터 포함됩니다.

| 오버로드 | 용도 |
|---|---|
| `peakCount(List<Double>, substractAlpha, emaAlpha)` | 기존 API. 기본 판정 기준을 씁니다. |
| `peakCount(List<Double>, substractAlpha, emaAlpha, PeakCriteria)` | 리스트 입력에 판정 기준을 지정합니다. |
| `peakCount(DoubleArray, substractAlpha, emaAlpha[, PeakCriteria])` | 배열을 한 번에 네이티브로 복사합니다. 큰 입력에 권장합니다. |

### 피크 판정 기준

`PeakCriteria`로 지정합니다. 값을 `null`로 두면 그 조건을 적용하지 않습니다. 기본값(`PeakCriteria.DEFAULT`)은 이전 버전에 고정되어 있던 값과 같습니다.

| 속성 | 기본값 | 단위 |
|---|---|---|
| `minProminence` | 75.0 | 필터링 후 신호 값 |
| `maxProminence` | `null` (제한 없음) | 필터링 후 신호 값 |
| `minWidth` ~ `maxWidth` | 15 ~ 250 | 샘플 수 |
| `windowLength` (wlen) | 250 | 샘플 수 |
| `relativeHeight` (rel_height) | 0.5 | |

값의 크기와 샘플링 주기에 따라 결과가 크게 달라집니다. 음수, NaN, 최솟값이 최댓값보다 큰 경우, `windowLength` 1 이하는 `IllegalArgumentException`으로 거부됩니다.

### 주의

- 빈 입력은 0을 반환합니다. `null` 리스트나 `null` 원소는 `IllegalArgumentException`을 던집니다.
- 호출한 스레드에서 동기적으로 계산합니다.
- 파라미터 이름은 `substractAlpha`(오타 그대로)입니다.

## 프로젝트 구조

```
peakcount/
  src/main/java/com/algorigo/peakcount/
    PeakCount.kt          공개 API. 입력 검증과 List → DoubleArray 변환
    PeakCriteria.kt       판정 기준과 기본값
    NativePeakCounter.kt  JNI 선언 (consumer-rules.pro가 이름을 유지)
  src/main/cpp/
    peakcount.cpp         JNI 어댑터 (배열 복사, 예외 변환)
    peak_pipeline.h/.cc   기저선 제거·평활화를 한 번에 처리하고 피크 수를 셉니다
    signalgo.h/.cc        EMA, find_peaks 이식 코드 (원본 저장소에서 복사)
    CMakeLists.txt
app/                      샘플 앱 (com.algorigo.peakcount.test)
docs/performance.md       성능 개선의 등가성 증명과 측정 결과
```

`signalgo.*`는 예전에 git submodule이었다가 파일로 복사되었습니다. 원본이 바뀌면 직접 다시 복사해야 합니다. 이 저장소의 `signalgo.cc`는 내부 함수가 입력을 복사하지 않도록 `const` 참조로 바꾼 상태이므로, 다시 복사할 때 이 변경을 유지하세요.

## 릴리즈

git-flow 브랜치 전략(`master`, `develop`, `feature/*`, `release/X.Y.Z`)을 사용합니다.

1. `peakcount/build.gradle`의 `versionStr`과 `app/build.gradle`의 `versionName`을 올립니다. 커밋 메시지 예: `version name 수정`
2. `master`에 머지하면 CircleCI가 `./gradlew build` 후 `./gradlew publish`를 실행합니다. `release/*`, `hotfix/*` 브랜치에서는 `-SNAPSHOT` 버전으로 배포됩니다.
3. `publish`와 `publishToMavenLocal`은 release AAR을 직접 빌드하고, POM에 의존성을 기록합니다(`android.publishing.singleVariant("release")`).
