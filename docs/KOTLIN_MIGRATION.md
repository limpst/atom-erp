# Kotlin 전환 규칙 (2026-11-29)

## 배경
- 요청: ERP 전체 시스템을 Kotlin 으로 구현하고, 화면은 Flutter 로 배포한다.
- 출발점: Java 21 · Spring Boot 3.5 · Spring Modulith 모듈형 모놀리스(모듈 13 · 공통 라이브러리 7). Java 652 파일.
- 원칙: 동작은 바꾸지 않는다. 언어만 바꾼다. 시험 수와 결과가 전환 전과 같아야 한다.

## 현황
- 2026-11-29 전환 끝. main · test 의 Java 는 모두 Kotlin 이다. 남은 `.java` 는 Spring Modulith `package-info.java` 뿐이다.
- 전체 Gradle 시험: **966개 · skip 5 · 실패 0**. 전환 전(2026-11-21)과 같다. suite 118개의 이름 · 수도 모두 같다. 기록 `docs/KOTLIN_TEST_PARITY_20261129.txt`.
- 모듈 묶음 8개를 병렬로 바꾼 뒤 merge 했다. merge 때 고친 것은 대부분 모듈 사이 nullability 차이다(아래 규칙 10).
- 화면: Flutter `apps/erp_flutter` (web + Android). React `apps/erp-web` 은 Flutter 가 같은 범위를 갖출 때까지 남겨 둔다.
- 배포: `render.yaml` + `deploy/render/` (데모 · 합성 데이터 · basic auth).

## 용어 정리
| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| JVM signature | 컴파일된 클래스가 밖에 보이는 이름 · 인자 형 | 다른 모듈이 부르는 모양. 바뀌면 그 모듈이 깨진다 |
| `@JvmRecord` | Kotlin data class 를 Java record 로 컴파일 | Java 쪽에서 `x()` 접근자가 그대로 보인다 |
| `@JvmStatic` | companion 함수를 Java static 메서드로 노출 | Java 쪽 `Foo.bar()` 호출이 그대로 동작 |
| all-open | Spring · JPA 클래스를 자동으로 `open` 으로 | AOP proxy · JPA proxy 가 동작하는 조건 |
| parity | 전환 전 · 후 시험 수와 결과가 같음 | 이 작업의 통과 기준 |

## 결론 — 지킬 규칙
1. 위치: `src/main/java/…/X.java` → `src/main/kotlin/…/X.kt`. 시험도 `src/test/kotlin`. 패키지 이름은 그대로. Java 파일은 `git rm`.
2. 예외: `package-info.java` (Spring Modulith `@ApplicationModule` · `@NamedInterface`) 는 Java 로 남긴다. Kotlin 에는 package-info 가 없다.
3. JVM signature 유지 (다른 모듈이 아직 Java 일 수 있다):
   - Java `record` → `@JvmRecord data class`. 필드 순서 · 이름 그대로.
   - static 메서드 · 상수 → `companion object` 안 `@JvmStatic fun` · `const val` · `@JvmField val`.
   - 기본값 인자를 Java 가 부르면 `@JvmOverloads`.
   - public API 의 `Optional<T>` 는 `Optional<T>` 그대로 둔다. nullable 로 바꾸지 않는다.
   - Java 가 checked exception 을 잡는 메서드는 `@Throws`.
   - 클래스 · 메서드 · 필드 이름 그대로. 이름 바꾸기 금지.
4. 의미 유지 (흔한 함정):
   - `BigDecimal`: Java `a.equals(b)` 는 scale 까지 비교, `a.compareTo(b) == 0` 은 값만 비교. 원래 쓴 것을 그대로 쓴다. Kotlin `==` 은 `equals` 다.
   - text block(`"""`) → raw string. Java text block 은 끝 줄바꿈을 남기는 경우가 있다. `trimIndent()` 는 남기지 않는다. 골든 · 해시 · 서식 문자열이면 결과를 문자 단위로 맞춘다.
   - 정수 나눗셈 · `long`/`int` 변환 · `Math.round` · `String.format` 은 같은 함수로.
   - `switch` → `when`. fall-through 가 있으면 풀어서 같은 결과.
   - 정규식: Java `String.matches` 는 전체 일치. Kotlin `Regex.matches` 도 전체 일치. `containsMatchIn` 과 헷갈리지 않는다.
   - JDBC 결과 · JSON 입력은 null 이 올 수 있다. 플랫폼 형을 nullable 로 받는다. `!!` 는 원래 코드가 NPE 를 냈을 자리에만.
   - static 이 아닌 inner class 는 `inner class`. static nested 는 그냥 nested.
5. Spring:
   - 생성자 주입은 primary constructor 로.
   - `@ConfigurationProperties` record 는 `@JvmRecord data class` 또는 생성자 바인딩 data class.
   - `@ConditionalOnProperty(name = "x")` 처럼 배열 인자는 `name = ["x"]`.
   - `"${...}"` 플레이스홀더는 Kotlin 문자열에서 `"\${...}"` 로 이스케이프.
6. 경고 = 오류 (`allWarningsAsErrors`, javac `-Werror` 와 같음). 경고를 끄려면 그 줄에만 `@Suppress("…")` 를 붙이고 이유를 주석으로.
7. 시험: JUnit 5 그대로. 메서드 이름 · `@DisplayName` · `@ParameterizedTest` 소스를 그대로 옮긴다. Mockito 는 그대로(`org.mockito.kotlin` 추가 금지 — 의존 늘리지 않음). `any()` 가 null 을 돌려 Kotlin non-null 인자에서 NPE 가 나면 common-testing 의 `com.atomeng.common.testing` 도우미(`anyK` · `eqK` · `captureK`, `MockitoKotlin.kt`)를 쓴다. 시험 파일 안에 새로 만들지 않는다(2026-12-03 통합).
8. 금지: SQL 마이그레이션(`db/`) · `migration-baseline.txt` · 골든 파일 수정. 시험 삭제 · `@Disabled` 추가. 새 기능 추가.
9. record 의 compact constructor 가 값을 고치면 `@JvmRecord` 로 옮길 수 없다. 그때는 일반 class + `@get:JvmName` 접근자로 이름을 같게 둔다(Properties 류).
10. 모듈 사이 API 는 Java 판에서 null 이 올 수 있던 인자 · 필드를 nullable 로 둔다. 예: `ProjectScopeResolver.isMember(UUID?, UUID?, LocalDate?)` — null 이면 Java 판처럼 SQL 행 없음 → false. 소비하는 쪽은 Java 판이 바로 역참조하던 곳만 `!!`.
11. Java `String.trim()` · `strip()` · `isBlank()` 는 Kotlin 기본 함수와 결과가 다르다(NBSP 등). 공통 도우미 `com.atomeng.common.core.text`(`isBlankJava` · `trimJava` · `stripJava` · `stripLeadingJava` · `splitJava`, common-core `JavaText.kt`)를 쓴다. 모듈 안에 새로 만들지 않는다(2026-12-03 통합).
12. KDoc 안의 `/**` (예: 경로 `/api/v1/x/**`)는 중첩 주석으로 읽혀 컴파일 오류가 난다.
13. `@JvmRecord data class` 의 `toString` 은 `X(a=…)` 이다(Java record 는 `X[a=…]`). 문자열에 기대는 곳은 직접 맞춘다.
14. 빌드는 `~/atom-erp-kt/kgradle.sh <인자>` 로만 돌린다(동시 2개 · 5G 상한). `./gradlew` 직접 호출 금지.
15. 모듈 사이 api(`*/api/**`)의 nullability 는 `docs/NULLABILITY_CONTRACT.md` 표가 계약이다. 바꾸면 `ApiNullabilityContractTest` 가 깨진다. 의도한 변경이면 `tools/gen_nullability_contract.sh` 로 표를 다시 만들어 같은 commit 에 넣는다(2026-12-03). common 라이브러리의 공개 port · SPI(업무 모듈이 구현하거나 부르는 interface · record, 예: `ProjectScopeResolver` · `CurrentActor` · `ObjectStorage`)도 같은 표에 들어 있다.

## 근거 — 확인 방법
- 모듈 시험: `~/atom-erp-kt/kgradle.sh :modules:<m>:test` → 전환 전 수와 같은지 `build/test-results` 로 센다.
- 통합 시험: `~/atom-erp-kt/kgradle.sh :apps:erp-server:test --tests '<모듈 관련 패턴>'`.
- 전체: `build-logs/run_all_tests.sh` (전환 전 기준 2026-11-21 Gradle 966 · 실패 0).

## 한 줄 요약
언어만 Kotlin 으로 바꾸고, 밖에 보이는 JVM signature 와 시험 결과는 그대로 둔다.
