# 성능 개선: 등가성 증명과 측정

`PeakCount.peakCount`의 결과를 바꾸지 않고 비용을 줄인 세 가지 변경을 정리합니다. 각 변경마다 결과가 같다는 근거(형식적 논증)와 측정값(경험적 근거)을 함께 적습니다.

## 요약

| 변경 | 위치 | 결과 동일성 근거 | 효과 |
|---|---|---|---|
| 1. List 원소를 Kotlin에서 꺼낸 뒤 배열 하나로 JNI 호출 | `PeakCount.kt`, `peakcount.cpp` | 호출 순서·예외 계약 보존 (논증 1) | JNI 경계 통과가 `2n + O(1)`회에서 `O(1)`회로 줄어듭니다 |
| 2. 기저선 제거와 평활화를 한 번의 제자리 루프로 합침 | `peak_pipeline.cc` | 같은 부동소수점 연산 순서 (논증 2) | 패스 2회 → 1회, 길이 `n` 할당 2개 → 0개 |
| 3. `find_peaks` 내부 함수가 입력을 복사하지 않음 | `signalgo.cc` | 순수 함수이고 별칭 쓰기가 없음 (논증 3) | 길이 `n` 복사 3회와 피크 벡터 복사 5회 제거 |

전체 시간 복잡도는 그대로 `O(n + P·w)`입니다. 여기서 `P`는 국소 최댓값 수이고, `w`는 `windowLength`(없으면 `n`)입니다. 바뀐 것은 상수 항과 메모리 사용량입니다.

## 논증 1. JNI 경계 비용

**이전.** 네이티브 코드가 원소마다 `List.get(i)`와 `Double.doubleValue()`를 JNI 업콜로 호출했습니다. 업콜은 원소당 2회씩, 모두 `2n`회입니다. 업콜은 매번 네이티브와 관리 코드의 경계를 넘고, JIT가 인라인할 수 없습니다.

**이후.** `PeakCount.peakCount(List, …)`가 관리 코드 안에서 `size()`를 한 번 읽습니다. 그다음 `get(i)`를 인덱스 순서대로 호출해 `DoubleArray`를 채우고, 네이티브를 한 번 호출합니다. 네이티브 쪽은 `GetDoubleArrayRegion` 한 번으로 `8n`바이트를 복사합니다.

**관찰 가능한 동작이 같은 이유.**

- 리스트에 대한 호출 순서가 같습니다. 두 구현 모두 `size()`를 한 번 호출하고, `get(0)`부터 `get(n-1)`까지 차례로 호출합니다. 각 원소는 `get` 직후 null 검사를 받습니다.
- 예외가 같습니다.
  - `null` 리스트는 `IllegalArgumentException("List must not be null")`입니다. 매개변수 타입을 `List<Double>?`로 바꿔서, Kotlin의 null 검사 예외(`NullPointerException`)가 끼어들지 않습니다. JVM 시그니처 `(Ljava/util/List;DD)I`는 그대로입니다.
  - `null` 원소는 `IllegalArgumentException("List contains null at index i")`입니다.
  - `get`이 던진 예외는 이전에는 JNI가 대기 예외로 들고 있다가 반환 시 전파했습니다. 이제는 Kotlin 코드에서 바로 전파됩니다. 호출자가 받는 예외 객체는 같습니다.
- 크기가 0 이하이면 두 구현 모두 0을 반환합니다.
- 달라지는 경우는 하나뿐입니다. 원시 타입 컬렉션을 거쳐 `Double`이 아닌 객체가 들어오면, 이전에는 잘못된 객체에 `doubleValue`를 호출했습니다. 이는 JNI 명세상 정의되지 않은 동작입니다. 이제는 `ClassCastException`이 발생합니다.

## 논증 2. 필터 결합 (`peakcount::detrend_and_smooth`)

입력을 `s₀ … sₙ₋₁`, 계수를 `a = substractAlpha`, `b = emaAlpha`라고 하겠습니다. `ā = 1.0 - a`, `b̄ = 1.0 - b`는 두 구현에서 같은 식으로 한 번 계산합니다.

참조 구현 `signalgo::subtract_ema`와 `signalgo::ema`는 다음을 계산합니다.

```
y₀ = s₀,  z₀ = s₀ - y₀,  yᵢ = yᵢ₋₁·ā + sᵢ·a,  zᵢ = sᵢ - yᵢ
e₀ = z₀,                 eᵢ = eᵢ₋₁·b̄ + zᵢ·b
```

결합 루프는 반복 `i`가 끝날 때 다음 불변식을 유지합니다.

> `baseline = yᵢ`, `detrended = zᵢ`, `smoothed = eᵢ`이고, `samples[0..i] = e₀..eᵢ`이며, `samples[i+1..n-1] = sᵢ₊₁..sₙ₋₁`이다.

- **기저.** `i = 0`일 때 코드는 `y₀ = s₀`, `z₀ = s₀ - y₀`, `e₀ = z₀`를 계산하고 `samples[0] = e₀`로 씁니다.
- **귀납.** 반복 `i`는 `samples[i]`를 쓰기 전에 읽습니다. 불변식에 따라 그 값은 아직 `sᵢ`입니다. 이어서 위 점화식과 같은 식 `baseline * ā + x * a`, `x - baseline`, `smoothed * b̄ + detrended * b`를 같은 피연산자 순서로 계산하고, `samples[i]`에만 씁니다.

IEEE-754의 덧셈, 뺄셈, 곱셈은 정확히 반올림되는 결정적 연산입니다. 같은 피연산자에 같은 연산을 같은 순서로 적용하면 같은 비트가 나옵니다. 따라서 `samples = ema(subtract_ema(s, a), b)`가 비트 단위로 성립합니다. 단 하나의 가정은, 컴파일러가 두 구현의 같은 모양의 식에 FMA 축약을 같은 방식으로 적용한다는 것입니다. 아래 측정에서 `-ffp-contract=on/off/fast` 세 모드 모두 비트 단위로 같았습니다.

이전 구현은 두 번의 패스에서 길이 `n`인 벡터 두 개를 `push_back`으로 키웠습니다. 결합 루프는 한 번의 패스로, 추가 할당 없이 처리합니다.

`count_peaks`는 결과 버퍼를 `std::move`로 `find_peaks`에 넘기고, 판정 기준을 직접 전달합니다. 그래서 `get_peaks_count`가 하던 복사(`push_back` `n`회)도 사라졌습니다.

## 논증 3. `find_peaks` 내부 복사 제거

`_local_maxima_1d`, `_peak_prominences`, `_peak_widths`는 매개변수를 읽기만 하고, 새 `peak_properties`를 만들어 값으로 반환합니다. 그러므로 값 전달을 `const` 참조로 바꿔도 함수가 읽는 값은 바뀌지 않습니다.

`find_peaks`의 `props = _peak_prominences(src, props.peaks, …)`처럼 인자가 대입 대상의 일부인 경우도 안전합니다. 대입은 함수가 반환한 뒤에 일어나므로, 함수가 실행되는 동안 `props.peaks`는 바뀌지 않습니다.

제거된 복사는 다음과 같습니다.

- 길이 `n`인 신호 복사 3회
- `peaks` 벡터 복사 1회
- `_peak_widths` 안의 `peaks`, `prominences`, `left_bases`, `right_bases` 복사 4회

한 호출에서 길이 `n` 버퍼를 할당하는 횟수는, JNI 변환부터 `_peak_widths`까지 이전에는 8개(`data`, `subtract_ema` 결과, `ema` 결과, `get_peaks_count`의 `sig`, `find_peaks` 인자, 내부 복사 3개)였습니다. 이제는 1개(`data`)입니다. 동시에 살아 있는 네이티브 버퍼도 최대 4개에서 1개로 줄었습니다.

`List` 오버로드는 그 대신 Java 힙에 길이 `n`인 `DoubleArray`를 하나 만듭니다. 그래서 아주 큰 입력에서는 메모리 부족이 네이티브 할당(`RuntimeException`으로 변환) 대신 Java 힙(`OutOfMemoryError`)에서 먼저 날 수 있습니다. `DoubleArray` 오버로드는 이 추가 할당이 없습니다.

## 측정

환경은 Apple M3 Pro, Apple clang 21(`-O2`), Oracle JDK 17.0.10(HotSpot)입니다. 입력은 진폭 1000, 주기 100샘플의 사인파에 선형 드리프트와 의사 난수 잡음(±100)을 더한 신호입니다. 계수는 `0.01 / 0.05`이고 판정 기준은 기본값입니다. 각 수치는 반복 실행의 중앙값입니다.

### 결과 동일성

| 검사 | 범위 | 결과 |
|---|---|---|
| 필터 출력 비트 해시, 피크 인덱스, 피크 수 | 신호 312개 × 계수 5쌍 × 판정 기준 7종 = 1,560 조합. FP 축약 `on`/`off`/`fast` 각각 | 모두 동일 |
| 기존 API 결과 | 고정 신호 11개 × 계수 3쌍 | 이전 구현의 기준값과 동일 |
| 기존 API의 경계 동작 (JVM + JNI) | `null` 리스트, 빈 리스트, `null` 원소, 원소 1개, `LinkedList`, 수정 불가 리스트, `get`이 예외를 던지는 리스트, NaN·무한대 | 반환값·예외 타입·메시지 모두 동일 |

### 네이티브 파이프라인 (C++만, 입력 복사 포함)

| n | 이전 | 이후 | 배율 | 필터 이전 → 이후 | `find_peaks` 이전 → 이후 |
|---|---|---|---|---|---|
| 1,000 | 8.2µs | 4.3µs | 1.9× | 3.2 → 1.3µs | 3.8 → 3.1µs |
| 10,000 | 76.0µs | 39.0µs | 1.9× | 28.7 → 12.8µs | 33.1 → 27.4µs |
| 100,000 | 891µs | 387µs | 2.3× | 484 → 125µs | 305 → 270µs |
| 1,000,000 | 8.78ms | 4.03ms | 2.2× | 3.99 → 1.34ms | 3.32 → 2.77ms |

### 전체 호출 (`PeakCount.peakCount`, HotSpot JVM에서 JNI 포함)

| n | 이전 `List` | 이후 `List` | 배율 | 이후 `DoubleArray` |
|---|---|---|---|---|
| 1,000 | 302µs | 5.8µs | 52× | 5.0µs |
| 3,000 | 901µs | 15.8µs | 57× | 12.5µs |
| 10,000 | 2.99ms | 49.7µs | 60× | 40.1µs |
| 100,000 | 29.9ms | 449µs | 66× | 389µs |
| 1,000,000 | 303ms | 5.29ms | 57× | 4.12ms |

이전 구현에서는 원소당 JNI 업콜 2회가 실행 시간의 대부분(n = 1,000에서 302µs 중 약 294µs)을 차지했습니다.

### 측정의 한계

- 전체 호출 측정은 데스크톱 HotSpot JVM에서 했습니다. Android ART의 JNI 비용은 다르므로, 기기에서의 배율은 측정하지 않았습니다. 업콜 수가 `2n`회에서 `O(1)`회로 줄어든다는 점은 런타임과 무관합니다.
- 네이티브 측정은 호스트 clang으로 했고, NDK 빌드 결과물로 하지 않았습니다. NDK가 만든 `.so`에 대해서는 JNI 심볼(`Java_com_algorigo_peakcount_NativePeakCounter_countPeaks`)이 4개 ABI 모두에 있는지만 확인했습니다.
- `PeakCountTest`(androidTest)는 Android용으로 컴파일했고, 같은 테스트 클래스를 호스트 JVM에서 호스트용 네이티브 라이브러리로 실행해 통과했습니다. 기기나 에뮬레이터에서는 실행하지 않았습니다.
