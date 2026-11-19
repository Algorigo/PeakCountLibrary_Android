# PeakCountLibrary_Android

1차원 신호에서 피크(봉우리) 개수를 세는 Android 라이브러리입니다. 연산은 C++(JNI)로 하며, 순서는 다음과 같습니다.

1. EMA를 빼서 기저선을 제거합니다.
2. EMA로 신호를 평활화합니다.
3. `scipy.signal.find_peaks`를 이식한 코드로 피크를 찾고 개수를 반환합니다.

원본 알고리즘은 `respiration_detect_time_domain_cpp`(호흡 검출)입니다.

- 배포 아티팩트: `com.algorigo.library:peakcount` (버전은 `peakcount/build.gradle`의 `versionStr`, 현재 `1.0.0`)
- 언어/스택: Kotlin + C++ (NDK, CMake)
- 최소 Android 버전: 5.1 (API 22)
- 루트 프로젝트 이름: `PeakCountApp`

## 빌드

### 요구 사항

- JDK 11
- Android SDK 32
- SDK Manager에서 설치한 NDK와 **CMake 3.18.1**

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

테스트는 템플릿 예제뿐입니다. `app` 모듈도 빈 템플릿이라 `:peakcount`를 사용하지 않습니다.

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
val samples: List<Double> = buffer.toList()   // 빈 리스트를 넘기면 앱이 종료됩니다

val count: Int = PeakCount.peakCount(
    samples,
    0.01,   // substractAlpha: 기저선 제거용 EMA 계수
    0.05,   // emaAlpha: 평활화용 EMA 계수
)
```

위 계수(0.01 / 0.05)는 `signalgo.cc`에 주석으로 남아 있는 원본 전처리 값입니다. 데이터에 맞게 조정하세요.

### 피크 판정 기준

판정 기준은 `signalgo.h`의 `get_peaks_count` 기본 인자에 고정되어 있고, Kotlin에서 바꿀 수 없습니다.

| 항목 | 값 | 단위 |
|---|---|---|
| 최소 prominence | 75.0 | 필터링 후 신호 값 |
| 최대 prominence | 제한 없음 | |
| 폭(width) | 15 ~ 250 | 샘플 수 |
| wlen | 250 | 샘플 수 |
| rel_height | 0.5 | |

값의 크기와 샘플링 주기에 따라 결과가 크게 달라집니다. 다른 기준이 필요하면 C++ 코드를 수정해야 합니다.

### 주의

- **빈 리스트**를 넘기면 네이티브 코드에서 앱이 종료됩니다.
- 호출한 스레드에서 동기적으로 계산합니다.
- 파라미터 이름은 `substractAlpha`(오타 그대로)입니다.

## 프로젝트 구조

```
peakcount/
  src/main/java/com/algorigo/peakcount/PeakCount.kt   JNI 선언
  src/main/cpp/
    peakcount.cpp     JNI 진입점 (List<Double> → std::vector, 필터 → 피크 카운트)
    signalgo.h/.cc    EMA, find_peaks 이식 코드 (원본 저장소에서 복사)
    CMakeLists.txt
app/                  빈 템플릿 앱 (com.algorigo.peakcount.test)
```

`signalgo.*`는 예전에 git submodule이었다가 파일로 복사되었습니다. 원본이 바뀌면 직접 다시 복사해야 합니다.

## 릴리즈

git-flow 브랜치 전략(`master`, `develop`, `feature/*`, `release/X.Y.Z`)을 사용합니다.

1. `peakcount/build.gradle`의 `versionStr`과 `app/build.gradle`의 `versionName`을 올립니다. 커밋 메시지 예: `version name 수정`
2. `master`에 머지하면 CircleCI가 `./gradlew build` 후 `./gradlew publish`를 실행합니다. `release/*`, `hotfix/*` 브랜치에서는 `-SNAPSHOT` 버전으로 배포됩니다.
3. 로컬에서 배포할 때는 `publish`가 AAR을 빌드하지 않으므로 `./gradlew :peakcount:assembleRelease`를 먼저 실행합니다.
