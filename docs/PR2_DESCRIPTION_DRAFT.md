<!--
PR #2 (limpst/atom-erp, feat/kotlin-flutter → master) 설명 갱신 초안 — 2026-12-04.
조정자가 아래 "--- 본문 시작 ---" 부터 "--- 본문 끝 ---" 까지를 PR 설명에 붙인다. 이 주석 블록은 붙이지 않는다.
제목 제안: Kotlin 전환 + Flutter 클라이언트 + Render 데모 + 고도화 A ~ Z1 (CST 청구 · 수금 PR #1 포함)
기존 설명(2026-11-29)의 "확인 안 된 것"(tus · FLD pull · Android OIDC · 도면 API · Docker 빌드)은 그 뒤 묶음 A · D 와 CI 로 해소되어 아래에서 고쳤다.
-->

--- 본문 시작 ---

## 배경
- Notion 설계(모듈 13개 FSD · TSD)는 Java 21 · Spring Boot 로 구현되어 있었다(Java 652 파일).
- 요청: 전체 시스템을 Kotlin 으로, 화면은 Flutter(web + Android)로, Render 에 배포.
- 그 뒤 같은 브랜치에 고도화 묶음 A ~ Z1 을 merge 했다. 현장 앱 · 드론 점검 · 결함 계보 · 다국어 · 다통화 · 운영 배포 준비 · CI 다.
- 이 브랜치는 PR #1(`feat/cst-billing-collection`, CST 청구 · 수금 · 통장 대사)을 포함한다. #1 head `4271509` 가 이 브랜치의 조상이다.

## 현황
| 항목 | 상태 |
|---|---|
| Kotlin 전환 | 끝. 남은 `.java` 는 Spring Modulith `package-info.java` 뿐 |
| 시험 parity(전환 직후) | Gradle 966 · skip 5 · 실패 0 = 전환 전(2026-11-21)과 같음. suite 118개 diff 0 |
| 마지막 로컬 전체 Gradle | 1,275개 · skip 5 (묶음 U, 2026-12-03). 그때 실패 1(nullability 계약 문서)은 `49694c1` 에서 다시 만듦 |
| CI (`.github/workflows/ci.yml`, 4 job) | `342a24e`(묶음 W) 모두 success. `bcff4e4`(Z1) 결과로 최종 확인 |
| 크기 | commit 96개(merge 포함) · 파일 1,730개 · +221,478 · −78,185 줄 |
| 새 마이그레이션 | V0052 ~ V0083 중 30개(빈 번호 V0059 · V0070, 배정 뒤 안 씀 V0084 ~ V0086). 기준선(`db/migration-baseline.txt`, 최대 V0051)은 바꾸지 않음 |
| Render | 데모만(내장 PostgreSQL · 합성 시드 · basic auth). 운영 아님 |
| 운영 배포 | 운영안 A(Render Singapore + 외부 S3 Object Lock) 결정. 체크리스트 A-1 ~ A-8 남음 |

## 용어 정리
| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| parity | 전환 전 · 후 시험 수와 결과가 같음 | 패리티 |
| JVM signature | 컴파일된 클래스가 밖에 보이는 이름 · 인자 형 | 바뀌면 부르는 모듈이 깨진다 |
| nullability 계약 | 모듈 사이 `api` 인자 · 필드가 null 을 받는지 적은 표. 시험으로 고정 | `docs/NULLABILITY_CONTRACT.md` |
| merge commit | 원래 commit 을 남기고 부모가 둘인 commit 으로 합치는 병합 방식 | 머지 커밋 |
| migration baseline | 배포된 마이그레이션 목록과 sha256. 목록의 파일은 바꿀 수 없다 | 마이그레이션 베이스라인 |
| preflight | 운영 기동 전에 환경변수 · DB 확장 · 마이그레이션 · Keycloak · S3 를 점검하는 스크립트 | 프리플라이트 |
| tus | 끊겨도 이어 올리는 업로드 규약 | 터스 |
| 4-eyes | 등록자와 승인자를 다른 사람으로 강제 | 포 아이즈 |

## 결론
- **병합 순서 추천: PR #1 먼저 → 이 PR. 두 번 모두 "Create a merge commit".** squash · rebase 금지(#1 을 squash 하면 이 PR 병합 때 cst 파일 충돌, 이 PR 을 squash 하면 묶음별 근거 commit 이 사라짐).
- 대안: 이 PR 하나만 merge commit 으로 병합. #1 head 가 `master` 에 들어가 #1 도 merged 로 표시된다(⚠️ 확인 필요).
- 기준선은 병합 뒤 · 운영 배포 직전에 사람이 V0083 까지 올린다(+30행 · −0행). 이 PR 에 넣지 않는다.
- 동작이 바뀌는 곳은 마이그레이션이 있는 묶음에 몰려 있다. dem · ptl · fcd 는 언어만 바뀌었다.
- 상세 계획 · 마이그레이션 순서표 · 배포 전 체크리스트 · 되돌리기 · 사람 결정 31건: `docs/MERGE_PLAN_PR1_PR2.md`.

## 근거 · 바뀐 점

### 모듈별
| 모듈 | 바뀐 것 | 마이그레이션 |
|---|---|---|
| 전체 백엔드 | Java → Kotlin 2.4.21 · `allWarningsAsErrors` · `-Xemit-jvm-type-annotations`. 규칙 `docs/KOTLIN_MIGRATION.md` | — |
| common-* · core | 공통 API 변경 2건(동작 동일): `DomainEvent.aggregateId(): UUID?` · `ProjectScopeResolver` 인자 nullable. `JavaText` · Mockito 도우미 통합. tus 공용 `ResumableChunks` | — |
| cst | (#1) 청구 · 수금 · 통장 대사 · 독촉 · 통장 줄 원장. 다통화 · 환율. 외화환산손익 `FX_REVAL`. 월 마감 환율 관문 409 `CST-409-041` · 더존 계정 매핑(4-eyes) · 환산손익 전표 행 | V0052 ~ V0057 · V0067 · V0073 · V0081 · V0082 |
| fac | 도면 시트 그림 API. 점검 주기 규칙 법령 원문 대조(잣대 변경). 읽기 GET 본문 끊김 재시도 | V0058 · V0075 |
| fld | 사진 tus · pull. 결함 계보 · Hungarian 회차 매칭 · 승계 상태 5종 · 잠금 승계 검사 `FLD-422-005` · 오래된 접근 불가 결함 다시 묻기 · `atom.fld.lineage.lock-requires-carry`(기본 true) | V0061 · V0077 |
| aip · services/aip-worker | AI 균열 검토 → 결함 초안 연결. 드론 영상 → 프레임(ffmpeg 워커) → AI 검토. 균열 라벨링 직무. 영상 이어 올리기 | V0060 · V0065 · V0068 · V0074 |
| eqp | 드론 비행계획 · 승인. 비행 로그 CSV/DAT. 비행 기준 법령 표(150 m 는 승인 기준 — 잣대 변경) | V0064 · V0076 |
| hrq | 표준사업장 고용 지표. 실제 어댑터 2개(`prod` 기동 차단 해소). 장애 정도 암호화 `PiiCipher` · 입력 API · CSV · 평문 칸 제거 | V0069 · V0071 · V0072 · V0079 · V0080 |
| sal | 점검 도래 자동 영업(기본 OFF). 제안 기술자 · 계약 서명 차단 409 `SAL-409-003` · `SAL-409-020` | V0062 · V0078 |
| qar | 보고서 AI 검토 화면. 조회 권한 PM · ENG(PROJECT) · SYSADMIN(ALL). en 보고서 코드 비교 | V0063 · V0083 |
| rpt | 다국어 보고서 ko · en · vi · ru | V0066 |
| dem · ptl · fcd | Kotlin 전환만 | — |
| apps/erp_flutter (신규) | web + Android. erp-web 전 화면 · FLD 오프라인 큐 · Android OIDC · WCAG 2.2 AA · 다국어 ko · en · vi(ARB 1,919키) | — |
| deploy · CI | Render 데모 · 운영 초안 `render.prod.yaml` · `preflight.sh` · 월 1회 DB 덤프 5년 보관 스크립트 · CI 4 job · Docker 의존성 층 + 429 재시도 | — |

### 묶음별 merge commit
A `1960868` · B `29bb62d` · C `099055e` · D `9d35b05` · G `1d9b67b` · F `e9aac8b` · E `03d91f9` · I `76666d2` · H `667baba` · K `1eea509` · J `9d98175` · N `7634b0d` · L `9b32110` · M `89e37a0` · O `20b2705` · P `8b26128` · Q `a6cf3f1` · U `ebfb2ff` · R `c5a3494` · T `d6735a3` · X `bfc86f9` · V `fbfc4fa` · W `342a24e` · Y1 `05e69f7` · Y3 `d8cb49c` · Y2 `1d7303a` · Z1 `bcff4e4`.

### 확인 안 된 것
- 실제 운영 서비스(외부 S3 Object Lock · 운영 Keycloak · Gotenberg)로 preflight 를 돌려 본 적이 없다. 대역 시험만 있다.
- Android OIDC 는 실제 Keycloak 으로 기기 로그인을 아직 안 했다. 카메라 촬영은 에뮬레이터 · 대역으로만 확인했다.
- en · vi 화면 문구는 기계 번역이다. 전부 `NEEDS_REVIEW`.
- 더존 전표는 스텁 어댑터뿐이다. FX 계정 매핑 표는 비어 있다(시드 없음).
- 부하 시험은 합성 시드 위 1회 측정이다(동시 50명 · p95 5.4 ms). 흔들림 폭은 아직 재지 않았다.

## 사람 결정 (병합에 필요한 것만 — 전체 31건은 `docs/MERGE_PLAN_PR1_PR2.md`)
- [ ] `bcff4e4` CI 4 job success 확인
- [ ] 병합 순서 · 방식: #1 먼저(merge commit) → 이 PR(merge commit), 또는 이 PR 하나
- [ ] Draft 해제(Ready for review) · 병합
- [ ] 병합 뒤 Render 데모가 볼 브랜치(`render.yaml` 은 `feat/kotlin-flutter` — 브랜치를 지우지 않는다)
- [ ] 운영 배포 브랜치 이름: `render.prod.yaml` 은 `main`, 저장소 기본은 `master`
- [ ] 운영 배포 직전 기준선 V0083 갱신(`-PupdateMigrationBaseline`)

병합 · 승인은 검토 뒤 사람이 한다.

한 줄 요약: Kotlin 전환(시험 parity)과 Flutter 화면 위에 고도화 A ~ Z1 과 PR #1 을 얹은 브랜치이며, #1 을 먼저 merge commit 으로 넣고 이 PR 을 merge commit 으로 넣은 뒤 배포 직전에 기준선을 V0083 까지 올리기를 권한다.

🤖 Generated with [Claude Code](https://claude.com/claude-code)

--- 본문 끝 ---
