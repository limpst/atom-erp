# PR #1 · #2 병합 계획 (2026-12-04)

병합 · 승인 · ready-for-review 전환 · 기준선 갱신은 모두 사람이 한다. 이 문서는 준비 목록이다.

## 배경

- PR #1 `feat/cst-billing-collection` → `master`: CST 청구 · 수금 · 통장 대사. 2026-11-07 열림. Java 판.
- PR #2 `feat/kotlin-flutter` → `master` (draft): Kotlin 전환 · Flutter 클라이언트 · Render 데모 · 그 뒤 고도화 묶음 A ~ Z1.
- #2 는 #1 을 포함한다. #1 의 원격 head `4271509` 는 #2 의 조상이다.
- 둘 다 같은 `master`(`a2bfdc7`)에서 갈라졌다. 그 뒤 `master` 는 움직이지 않았다.
- 사용자가 "PR #1 · #2 병합 준비" 를 골랐다. 이 문서는 병합 순서 · 마이그레이션 · 배포 전 확인 · 되돌리기 · 남은 결정을 한곳에 모은다.

## 현황 (2026-12-04 19:55 KST 기준)

| 항목 | 값 | 출처 |
|---|---|---|
| `master` | `a2bfdc7` (로컬 = 원격) | `git rev-parse` |
| PR #1 head | 원격 `4271509`. 로컬 브랜치는 `cdf55fb` 로 docs commit 3개가 더 있다(`84927d4` · `34e4085` · `cdf55fb`). 셋 다 #2 에는 들어 있다 | `git ls-remote` |
| PR #2 head | `bcff4e4` (로컬 = 원격). `master..` commit 96개(merge 포함) | `git log --oneline master..feat/kotlin-flutter` |
| PR #2 크기 | 파일 1,730개 · +221,478 · −78,185 줄 | `git diff --stat` |
| GitHub mergeable | #1 · #2 모두 `MERGEABLE` | `gh pr view` |
| CI | `342a24e`(묶음 W) 4개 job 모두 success. `bcff4e4`(Z1) 는 실행 중 | `gh run list` |
| 마지막 전체 Gradle 시험(로컬) | 1,275개 · 실패 1 · skip 5 (묶음 U, 2026-12-03). 실패 1 은 nullability 계약 문서 차이였고 `49694c1` 에서 다시 만들었다 | `docs/CI_BUILD_DEPLOY.md` §묶음 U-6 |
| 기준선 | `db/migration-baseline.txt` 48행, 최대 `V0051`. #2 는 이 파일과 V0051 이하 SQL 을 바꾸지 않았다 | `git diff master..feat/kotlin-flutter -- db/` |
| 새 마이그레이션 | `V0052` ~ `V0083` 중 30개 파일(빈 번호 `V0059` · `V0070`). 배정 뒤 안 쓴 번호 `V0084` ~ `V0086` | 아래 표 |
| 저장소 설정 | 기본 브랜치 `master` · 보호 규칙 없음 · merge/squash/rebase 모두 허용 · 병합 뒤 브랜치 자동 삭제 꺼짐 | `gh repo view` |

## 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| merge commit | 두 브랜치를 합치며 부모가 둘인 commit 을 하나 만드는 병합 방식. 원래 commit 이 그대로 남는다 | 머지 커밋 |
| squash merge | PR 의 commit 전부를 새 commit 하나로 눌러 넣는 병합 방식. 원래 commit SHA 는 `master` 에 들어가지 않는다 | 스쿼시 머지 |
| ancestor | 어떤 commit 에서 부모를 따라 거슬러 가면 닿는 commit | 앤시스터 |
| Flyway | DB 스키마 버전 관리 도구. 기동 때 새 마이그레이션 SQL 을 순서대로 적용한다 | 플라이웨이 |
| migration baseline | `db/migration-baseline.txt`. 배포된 마이그레이션 목록과 sha256. 목록의 파일은 바꿀 수 없다 | 마이그레이션 베이스라인 |
| `-PupdateMigrationBaseline` | `MigrationBaselineTest` 를 돌릴 때 기준선 파일을 다시 쓰게 하는 Gradle 속성 | 업데이트 마이그레이션 베이스라인 |
| out-of-order | 이미 적용된 최대 번호보다 낮은 번호를 나중에 적용하는 것. 이 저장소는 금지(`false`) | 아웃 오브 오더 |
| preflight | 운영 기동 전에 환경변수 · DB 확장 · 마이그레이션 · Keycloak · S3 를 점검하는 스크립트 `deploy/prod/preflight.sh` | 프리플라이트 |
| 4-eyes | 등록자와 승인자를 다른 사람으로 강제하는 규칙 | 포 아이즈 |
| `git revert -m 1` | merge commit 이 넣은 변경을 되돌리는 새 commit 을 만든다. `-m 1` 은 첫 부모(`master`) 쪽을 기준으로 삼는다 | 깃 리버트 |
| PII | 개인정보. 여기서는 장애 정보(민감정보)와 직원 정보 | 피아이아이 |

## 결론

1. **추천 병합 순서: #1 먼저 → #2. 두 번 모두 "Create a merge commit".**
   - squash · rebase 는 쓰지 않는다. #1 을 squash 하면 `4271509` 가 `master` 에 들어가지 않는다. 그러면 #2 병합 때 cst 파일마다 충돌이 난다(#2 가 같은 Java 파일을 지우고 Kotlin 으로 다시 썼기 때문).
   - #2 를 squash 하면 commit 96개의 기록(묶음별 근거)이 사라지고, #1 이 자동으로 "merged" 표시가 되지 않는다.
2. **대안: #2 하나로 병합(merge commit).** #1 의 head `4271509` 가 `master` 에 들어가므로 GitHub 가 #1 도 merged 로 표시한다(⚠️ 확인 필요 — 표시되지 않으면 #1 을 "병합됨, #2 로" 댓글과 함께 닫는다).
3. 어느 쪽이든 **병합 뒤 · 운영 배포 직전**에 사람이 기준선을 `V0083` 까지 올린다(아래 "기준선 갱신 절차"). 병합과 같은 commit 에 넣지 않는다.
4. 운영 배포는 병합과 별개다. 운영안 A 체크리스트(A-1 ~ A-8) · preflight 5묶음 PASS · 법무 회신 전에는 실제 개인정보를 넣지 않는다.
5. 병합 전에 꼭 할 것은 세 가지다: `bcff4e4` CI 4개 job success 확인 · #2 draft 해제(사람) · 병합 방식 "merge commit" 선택.

### 병합 순서 장단점

| 안 | 장점 | 단점 | 판단 |
|---|---|---|---|
| (가) #1 먼저 → #2 (merge commit 두 번) | 검토 단위가 나뉜다. #1 은 CST 하나(Java)라 따로 읽기 쉽다. #1 병합 뒤 #2 diff 가 줄어든다. PR 기록이 설계 순서와 같다 | 두 번 누른다. 두 병합 사이 `master` 는 Java CST 판이다(CI workflow 는 #2 에만 있어 그 사이 `master` CI 가 없다) | **추천** |
| (나) #2 하나 (merge commit) | 한 번에 끝난다. `master` 가 중간 상태(Java CST)를 거치지 않는다 | 검토 단위가 1,730 파일 하나다. #1 표시는 GitHub 동작에 기댄다 | 가능 |
| (다) #1 squash → #2 | 없음 | #2 병합 때 cst 파일 modify/delete 충돌 | 쓰지 않는다 |
| (라) #2 squash | `master` 이력이 한 줄 | 묶음 A ~ Z1 근거 commit 이 사라짐 · #1 자동 표시 안 됨 | 쓰지 않는다 |

### 사람이 누를 순서 (안 가)

```text
0. PR #2 CI(bcff4e4) 4개 job success 확인 — Gradle · Flutter · erp-web · docker
1. PR #1 → "Create a merge commit" (squash 금지)
2. PR #2 → draft 해제(Ready for review) → base 가 master 인지 확인 → mergeable 확인
3. PR #2 → "Create a merge commit"
4. 병합 뒤 master 에서 CI 한 번 확인(ci.yml 은 push 에도 돈다)
5. 브랜치는 지우지 않는다 — Render 데모 render.yaml 이 branch: feat/kotlin-flutter 를 본다(아래 결정 D-2)
```

## 변경 요약 (모듈별)

출처: `git log --oneline master..feat/kotlin-flutter` · merge commit 메시지 · `git diff --numstat`.

| 모듈 · 위치 | 바뀐 것 | 마이그레이션 |
|---|---|---|
| 전체 백엔드 | Java → Kotlin 2.4.21. 동작 동일, 전환 직후 시험 966 · skip 5 · 실패 0 parity(`docs/KOTLIN_TEST_PARITY_20261129.txt`). 규칙 `docs/KOTLIN_MIGRATION.md` | — |
| common-* · core | Kotlin 전환. 공통 API 변경 2건(동작 동일): `DomainEvent.aggregateId(): UUID?` · `ProjectScopeResolver` 인자 nullable. Java 문자열 도우미 `JavaText.kt` · Mockito 도우미 통합(E). tus 이어 올리기 공용화 `ResumableChunks`(L). nullability 계약 표 `docs/NULLABILITY_CONTRACT.md` + `ApiNullabilityContractTest` | — |
| cst | (#1) 청구 · 수금 · 통장 대사 · 독촉 · 통장 줄 원장. 다통화 원가 · 환율(I). 외화환산손익 `FX_REVAL` 원장 행(L). 월 마감 환율 관문 409 `CST-409-041` · 더존 계정 매핑(4-eyes) · 환산손익 전표 행(V) | V0052 ~ V0057 · V0067 · V0073 · V0081 · V0082 |
| fac | 도면 시트 그림 API(A). 점검 주기 규칙을 법령 원문으로 대조(M, 잣대 변경 — `docs/INSPECTION_CYCLE_RULES.md`). 건축HUB 읽기 GET 본문 끊김 재시도 `Retry.read`(W) | V0058 · V0075 |
| fld | 현장 앱 사진 tus · pull(A). 결함 계보(B) · Hungarian 회차 매칭 + golden(K). 승계 상태 원문 5종(M). 회차 매칭 화면 · 잠금 승계 검사 `FLD-422-005`(X). "미발견" 이름 통일 · 오래된 접근 불가 결함 다시 묻기 · `atom.fld.lineage.lock-requires-carry`(Z1) | V0061 · V0077 |
| aip · services/aip-worker | AI 균열 검토 → 결함 초안 연결(B). 드론 영상 → 프레임 → AI 검토(H). 균열 라벨링 직무(G). 영상 이어 올리기(L). ffmpeg 프레임 추출 워커 실제 구현(P) | V0060 · V0065 · V0068 · V0074 |
| eqp | 드론 비행계획 · 승인 상태 기계(H). 비행 로그 CSV/DAT(L). 비행 기준 법령 표(M, 150 m 는 상한이 아니라 승인 기준 — 잣대 변경) | V0064 · V0076 |
| hrq | 표준사업장 고용 지표(G). 실제 어댑터 2개로 `prod` 기동 차단 해소 · 장애 정도 암호화 `PiiCipher`(J). 장애 · 임금 입력 API · CSV 일괄 · 평문 칸 제거(Q) | V0069 · V0071 · V0072 · V0079 · V0080 |
| sal | 점검 도래 자동 영업(C, 기본 OFF). 제안 기술자 · 계약 서명 차단 HARD 409 `SAL-409-003` · 등급 여력 부족 409 `SAL-409-020`(O). 자동 영업 cron 설정(T) | V0062 · V0078 |
| qar | 보고서 AI 검토 화면(C). AI 검토 결과 조회 권한 PM · ENG · SYSADMIN(W). en 보고서 결함물량표 코드 비교(W) | V0063 · V0083 |
| rpt | 다국어 보고서 ko · en · vi · ru · 용어집(I). 결함물량표 `rowCodes`(W) | V0066 |
| dem · ptl · fcd | Kotlin 전환만. 동작 변경 없음 | — |
| apps/erp-server | 시험 Kotlin 전환. Flutter web same-origin 서빙(D). 교차 모듈 시나리오 시험(U). 부하 시험 `com.atomeng.perf.*`(Y1, 기본 제외, p95 5.4 ms). 시험 JVM 힙 2g | — |
| apps/erp_flutter (신규) | web + Android 클라이언트. erp-web 전 화면 · FLD 오프라인 큐 · Android OIDC(D) · WCAG 2.2 AA(G) · 다국어 ko · en · vi(N · R · X · Y2, ARB 1,919키, en · vi 는 `NEEDS_REVIEW`) · 에뮬레이터 점검(Y3) | — |
| apps/erp-web | 남겨 둔다. #1 의 미수 · 독촉 화면. 삭제 조건은 `docs/ERP_WEB_TO_FLUTTER.md` | — |
| deploy · CI | `render.yaml`(데모) · `deploy/render/`(Docker 의존성 층 Y1) · 운영 초안 `render.prod.yaml` · `deploy/prod/preflight.sh` · 월 1회 DB 덤프 5년 보관 스크립트(P) · Keycloak `field-app` redirect · `.github/workflows/ci.yml` 4 job | — |

## 마이그레이션 순서표 V0052 ~ V0086

모두 기준선 밖 새 파일이다. 이름 규칙 `V<번호>__<모듈>_<설명>.sql`. 번호는 전역 단조. 출처: 각 SQL 머리 주석 · `git log --diff-filter=A`.

| 번호 | 모듈 | 내용 | 넣은 commit (묶음) |
|---|---|---|---|
| V0052 | cst | 청구 `invoice` · 입금 `bank_receipt` · 배분 `receipt_allocation` · 미수 · aging 함수 | `b153ea7` (#1) |
| V0053 | cst | 청구 · 수금 세부 권한 19건(FIN 제안 · ADMIN/EXEC 확정) | `b153ea7` (#1) |
| V0054 | cst | 배분 제안 표 · 청구 번호 시퀀스 | `b20a29c` (#1) |
| V0055 | cst | PM 의 `cst:receivable:read` 삭제(19 → 18건) | `b20a29c` (#1) |
| V0056 | cst | 독촉 `dunning_notice` · 보류 `dunning_hold` | `282e165` (#1) |
| V0057 | cst | 통장 줄 원장 `bank_line` | `5ab3fb8` (#1) |
| V0058 | fac | 도면 시트 그림(단일 이미지) | `36d7f61` (A) |
| V0059 | — | 빈 번호(쓰지 않음) | — |
| V0060 | aip | AI 균열 제안 → FLD 결함 초안 연결 1회 기록 | `ca7ce2f` (B) |
| V0061 | fld | 결함 계보 이벤트 · 프로젝션 | `ca7ce2f` (B) |
| V0062 | sal | 점검 도래 자동 영업(기본 OFF) | `cbc599b` (C) |
| V0063 | qar | AI 지적 조치 메모 · 다시 검토 요청 | `cbc599b` (C) |
| V0064 | eqp | 드론 비행계획 · 승인 상태 기계 | `18fb00d` (H) |
| V0065 | aip | 드론 영상 · 프레임 추출 Job | `18fb00d` (H) |
| V0066 | rpt | 리비전 언어 · 언어별 템플릿 | `c890dd3` (I) |
| V0067 | cst | 환율 `fx_rate` · 계약 통화 · 외화 원가 | `c890dd3` (I) |
| V0068 | aip | 균열 라벨링 할당 · 제출 | `3fcb782` (G) |
| V0069 | hrq | 장애 정보 · 월 임금 · 표준사업장 규칙 | `3fcb782` (G) |
| V0070 | — | 빈 번호(쓰지 않음) | — |
| V0071 | hrq | 장애 정도 암호화 칸 `severity_enc` · 드론 조종자 증명 종별 규칙 | `c94d95e` (J) |
| V0072 | hrq | 표준사업장 요건 · 최저임금 법령 대조 값 | `c94d95e` (J) |
| V0073 | cst | 외화환산손익 `FX_REVAL` 원장 행 | `60046d8` (L) |
| V0074 | aip | 드론 영상 이어 올리기(tus) | `60046d8` (L) |
| V0075 | fac | 점검 주기 규칙 법령 원문 대조 | `9675ba2` (M) |
| V0076 | eqp | 드론 비행 법령 기준값 표 | `9675ba2` (M) |
| V0077 | fld | 승계 상태 5종 | `c4908b7` (M) |
| V0078 | sal | 제안 기술자 | `2d80cf4` (O) |
| V0079 | hrq | 장애 정보 · 월 임금 입력 이력 · CSV · 입력 권한 | `090fc0a` (Q) |
| V0080 | hrq | 평문 장애 정도 칸 `severity` 제거(되돌릴 수 없음, 아래 위험 R-3) | `090fc0a` (Q) |
| V0081 | cst | `FX_REVAL` → 더존 계정 매핑 표(시드 없음 · 4-eyes) | `d49d669` (V) |
| V0082 | cst | 외화환산손익 더존 전표 기록 | `d49d669` (V) |
| V0083 | qar | AI 검토 결과 조회 권한 PM · ENG(PROJECT) · SYSADMIN(ALL) | `29fd17b` (W) |
| V0084 | — | 배정 뒤 안 씀(묶음 W, README §2-1) | — |
| V0085 | — | 배정 뒤 안 씀(묶음 Y 계열로 추정 — commit 메시지에 기록 없음, ⚠️ 확인 필요) | — |
| V0086 | — | 배정 뒤 안 씀(묶음 Z1 commit 메시지 "V0086 미사용") | — |

- 파일 수: 30개(32개 번호 − 빈 번호 2). 기준선 48행 + 30 = 78행이 된다. 시험 탐침 `V9001` 은 시험 리소스라 기준선에 들어가지 않는다.
- Flyway 는 빈 번호를 허용한다. 빈 번호를 나중에 채우면 안 된다(기준선 갱신 뒤에는 `MigrationBaselineTest` 가 막는다).
- 다음 새 파일은 **V0087** 부터 쓴다. V0084 ~ V0086 은 다른 작업자가 잡았던 번호라 다시 쓰지 않는다.
- README §2-1 표는 V0064 ~ V0067 을 "진행 중" 으로 두고 V0071 ~ V0082 행이 없다. 위 표가 최신이다. README 수정은 기준선 갱신 commit 때 함께 한다.

### 기준선 갱신 절차 (병합 뒤 · 배포 직전 · 사람이 실행)

규칙 근거: README §2-1 규칙 7 · `apps/erp-server/build.gradle.kts` 53 ~ 55행 · `MigrationBaselineTest.kt`.

```bash
# 0) 병합이 끝난 master 에서
git switch master && git pull --ff-only

# 1) 다른 브랜치 · worktree 가 새 마이그레이션을 만들고 있지 않은지 확인
git ls-remote origin 'refs/heads/*'
git worktree list
git ls-files | grep -E '/V[0-9]{4}__.*\.sql$' | grep -v test-upgrade-probe | wc -l   # 78 이어야 한다

# 2) 기준선 다시 쓰기 (이 PC 는 KOTLIN_MIGRATION 규칙 14 — kgradle.sh 로)
~/atom-erp-kt/kgradle.sh :apps:erp-server:test --tests '*MigrationBaselineTest*' -PupdateMigrationBaseline
#   다른 PC: ./gradlew :apps:erp-server:test --tests '*MigrationBaselineTest*' -PupdateMigrationBaseline

# 3) diff 확인 — 지운 줄(-)이 0 이고 더한 줄(+)이 30 이어야 한다
git diff --stat db/migration-baseline.txt
git diff db/migration-baseline.txt | grep -c '^-[0-9]'    # 0
git diff db/migration-baseline.txt | grep -c '^+[0-9]'    # 30
tail -1 db/migration-baseline.txt                          # 0083 | qar | ...

# 4) 속성 없이 다시 시험
~/atom-erp-kt/kgradle.sh :apps:erp-server:test --tests '*MigrationBaselineTest*' --tests '*MigrationUpgradePathTest*'

# 5) commit (README §2-1 "기준선 최대 V0051" 문장도 V0083 으로) → PR 로 올려 사람이 병합
git switch -c chore/migration-baseline-v0083
git add db/migration-baseline.txt README.md
git commit -m "chore(db): 마이그레이션 기준선 V0083 — 릴리스 전 등록"
```

- 갱신 뒤에는 V0052 ~ V0083 파일 내용을 바꿀 수 없다. 고칠 것이 생기면 새 번호(V0087 ~)로 더한다.
- `-` 줄이 하나라도 나오면 멈춘다. 이미 배포된 파일이 바뀌었다는 뜻이다.
- 갱신은 운영 DB 에 처음 적용하기 직전에 한다. 데모(Render)는 내장 PostgreSQL 을 매번 새로 만들므로 기준선과 무관하다.

## 운영 배포 전 체크리스트

병합과 따로 한다. 하나라도 ☐ 면 운영에 실제 개인정보를 넣지 않는다. 출처 링크는 각 줄 끝.

| # | 할 일 | 끝 조건 | 출처 |
|---|---|---|---|
| P-1 | 운영안 A(Render Singapore + 외부 S3 Object Lock) 체크리스트 A-1 ~ A-8 | 8개 ☑ (지금 A-8 ② 스크립트만 ◐) | [PROD_DEPLOYMENT_PLAN.md](PROD_DEPLOYMENT_PLAN.md) §A 남은 일 |
| P-2 | 법무 질의서 발송 · 회신 | 회신 3건(장애 정보 처리 근거 · 암호문 국외 보관 · 앱 메모리 경유) | [LEGAL_QUERY_PII_OVERSEAS.md](LEGAL_QUERY_PII_OVERSEAS.md) §9 · §10 |
| P-3 | 장애 정보 국내 보관 안 선택 | (a) · (a+) · (b) · (c) 중 하나. 회신 뒤 | [PII_DOMESTIC_STORAGE.md](PII_DOMESTIC_STORAGE.md) §7 |
| P-4 | PII 키 `ATOM_PII_KEY_V1`(base64 32바이트) 생성 · 보관 | 없으면 `prod` 기동 거부. 키는 Render 화면 `sync: false` 로만 · 오프라인 사본 | [PROD_DEPLOYMENT_PLAN.md](PROD_DEPLOYMENT_PLAN.md) §빈 곳 2 |
| P-5 | 나머지 필수 환경변수(`REQUIRED_VARS` 14개 — DB 5 · Keycloak 2 · S3 4 · `ATOM_FCD_TOKEN_HMAC_V1` · `ATOM_PII_KEY_V1` · `GOTENBERG_URL`) | preflight 묶음 1 PASS | `deploy/prod/preflight.sh` 72행 · `deploy/prod/erp.env.example` |
| P-6 | Keycloak 운영 realm 에 redirect `com.atomeng.erp:/oauth2redirect` 추가 · `KC_HOSTNAME` 도메인 | 관리 콘솔 › Clients › field-app 에 값 있음 · 실제 기기 로그인 1회 | `deploy/keycloak/README.md` §4 · [CI_BUILD_DEPLOY.md](CI_BUILD_DEPLOY.md) |
| P-7 | 더존 FX 계정 매핑 입력 · 승인 | `cst.fx_account_mapping` 에 회사별 GAIN · LOSS 행이 APPROVED(등록 FIN/ADMIN ≠ 승인 EXEC). 없으면 환산손익 전표 자동 = FAILED · 수동 422 `CST-422-081` | `V0081` 주석 · [prompt_bible/08_CST.md](prompt_bible/08_CST.md) |
| P-8 | 월 마감 전 환율 입력 | 외화 계약 통화마다 말일 전 7일 안 환율. 없으면 월 마감 409 `CST-409-041` | `d49d669` commit 메시지 |
| P-9 | 더존 전표 실제 어댑터 | 지금은 `StubDouzoneVoucherAdapter` 뿐 · 운영 가드 없음 | [PROD_DEPLOYMENT_PLAN.md](PROD_DEPLOYMENT_PLAN.md) §빈 곳 4 |
| P-10 | Gotenberg + H2Orestart 이미지 | 없으면 preflight FAIL | 같은 문서 A-7 |
| P-11 | PostGIS 사용 여부 | 첫 설치 때 한 번 정한다. 바꾸면 Flyway validate 실패 | 같은 문서 §남은 일 |
| P-12 | 기준선 V0083 갱신 | 위 절차 3) 의 숫자 0 · 30 | 이 문서 |
| P-13 | `render.prod.yaml` 의 `branch: main` 수정 | 저장소 기본 브랜치는 `master` 다. 그대로 적용하면 배포할 브랜치가 없다 | `deploy/render/render.prod.yaml` 26행 |
| P-14 | preflight 5묶음 | `ATOM_ENV_FILE=… deploy/prod/preflight.sh` exit 0 → `run-erp.sh` | [PROD_DEPLOYMENT_PLAN.md](PROD_DEPLOYMENT_PLAN.md) §근거 |
| P-15 | 첫 DB 덤프 · 첫 분기 복원 시험 | `deploy/prod/backup/README.md` 절차 1회 | 같은 문서 A-8 ② |

## 되돌리는 방법

| 시점 | 방법 | 주의 |
|---|---|---|
| 병합 전 | PR 을 닫지 않고 draft 로 둔다. 아무 것도 바뀌지 않는다 | — |
| #1 만 병합한 뒤 | `git revert -m 1 <#1 merge SHA>` 를 PR 로 올린다 | 그 뒤 #2 를 병합하면 revert 가 #1 변경을 다시 지운 상태로 충돌할 수 있다. #2 를 병합하려면 먼저 "revert 의 revert" 를 한다 |
| 둘 다 병합 · 운영 배포 전 | 역순으로 `git revert -m 1 <#2 merge SHA>` → `git revert -m 1 <#1 merge SHA>` | 데모 DB 는 매번 새로 만들어 DB 조치가 없다. 다시 넣을 때는 revert 의 revert |
| 운영 DB 에 적용한 뒤 | **코드 revert 만으로 되돌리지 않는다.** 앞으로 고치기(새 번호 V0087 ~)가 기본이다. 정말 되돌려야 하면 배포 직전 `pg_dump` 또는 PITR 로 DB 를 복원하고 그 commit 의 이미지로 다시 띄운다 | V0080 이 평문 칸 `severity` 를 지운다. 옛 코드가 새 스키마에서 동작한다는 보장이 없다(Flyway 의 future 무시 동작에 기대지 않는다) |

- 운영 첫 배포 직전에 빈 DB 라도 덤프를 한 번 떠 둔다. 되돌림 기준점이 된다.
- `feat/kotlin-flutter` 브랜치는 병합 뒤에도 지우지 않는다. 데모 `render.yaml` 이 이 브랜치를 본다.

## 위험

| # | 위험 | 영향 | 줄이는 법 |
|---|---|---|---|
| R-1 | squash 로 병합 | cst 파일 충돌 · 근거 commit 소실 | 두 번 모두 "Create a merge commit". 저장소가 squash 를 허용하므로 누를 때 확인 |
| R-2 | `bcff4e4` CI 결과 전에 병합 | 묶음 Y1 · Y2 · Y3 · Z1 은 CI 를 아직 통과하지 않았다 | 4개 job success 를 본 뒤 병합 |
| R-3 | V0080 평문 칸 제거는 되돌릴 수 없다 | 평문 행이 남은 DB 에서는 기동 실패(설계된 안전장치) | 운영 DB 는 새로 만든다. 옛 DB 라면 `SPRING_FLYWAY_TARGET=0079` 로 한 번 기동해 암호화 이전 → 다시 기동 |
| R-4 | 월 마감 동작 변경 | 외화 계약 통화의 말일 환율이 없으면 월 마감이 409 로 막힌다 | 운영 첫 월 마감 전 환율 입력 순서를 회계 담당에게 알린다(P-8) |
| R-5 | 기준선 갱신 중 다른 작업자의 새 마이그레이션 | 기준선에 덜 끝난 파일이 들어가 영구 고정 | 절차 1) 에서 브랜치 · worktree 확인. 지금 잠긴 worktree 3개(`agent-a07ea…` · `agent-a7a7…` · `agent-ae2b…`)가 `bcff4e4` 에 있다 |
| R-6 | `render.prod.yaml` 이 `branch: main` | 운영 Blueprint 적용 실패 또는 엉뚱한 브랜치 | P-13 |
| R-7 | 로컬 `feat/cst-billing-collection` 이 원격보다 docs 3개 앞섬 | #1 에는 없다. #2 로 들어가므로 내용 손실은 없다 | #1 에 push 하지 않아도 된다. 필요하면 조정자가 push |
| R-8 | PR #2 검토량 | 1,730 파일. 사람이 다 읽기 어렵다 | 위 모듈별 표 · 묶음별 merge commit 단위로 읽는다. 동작 변경은 마이그레이션이 있는 묶음에 몰려 있다 |
| R-9 | en · vi 화면 문구 | 기계 번역 · 전부 `NEEDS_REVIEW` | 운영 전 원어민 확인(결정 표 H-26) |

## 남은 사람 결정 (한 표)

각 문서의 "사람 결정" · "사람 확인" · "남은 일" 절을 모았다. 이미 결정된 항목(운영안 A · 자동 영업 기본 OFF · 미발견 이름 · 잠금 검사 설정 · 도면 타일 FAC 담당 · CST Step 번호 · 짝 점수 기준 · HRQ 실제 어댑터 · V0083 권한)은 뺐다.
"언제" 칸: 병합 전 = 이번 병합에 필요 · 배포 전 = 운영 첫 배포 전 · 나중 = 운영 뒤에도 된다.

| # | 결정할 것 | 지금 동작(결정 전) | 누가 | 언제 | 출처 |
|---|---|---|---|---|---|
| H-1 | 병합 순서 · 방식(안 가 / 나) | 둘 다 열림 · #2 draft | 사용자 | 병합 전 | 이 문서 §결론 |
| H-2 | 병합 뒤 Render 데모가 볼 브랜치(`feat/kotlin-flutter` 유지 또는 `master` 로) | `render.yaml` `branch: feat/kotlin-flutter` · autoDeploy | 사용자 | 병합 전 | `render.yaml` 8행 |
| H-3 | 운영 배포 브랜치 이름(`render.prod.yaml` 의 `main` → `master`?) | `main`(저장소에 없음) | 사용자 | 배포 전 | `deploy/render/render.prod.yaml` 26행 |
| H-4 | 외부 S3 업체 · 버킷 · 키(A-1 · A-2) | 미정 | 사람(계약 · 비용) + 운영 | 배포 전 | [PROD_DEPLOYMENT_PLAN.md](PROD_DEPLOYMENT_PLAN.md) A-1 · A-2 |
| H-5 | 국외 이전 처리방침 공개(A-3) | 미공개 | 법무 · 경영지원 | 배포 전 | 같은 문서 A-3 |
| H-6 | 법무 확인 5항목(A-4) · 질의서 발송 | 초안만(`LEGAL_QUERY_PII_OVERSEAS.md`) — self 메일 먼저 · 자동 발송 금지 | 법무 | 배포 전 | 같은 문서 A-4 · [LEGAL_QUERY_PII_OVERSEAS.md](LEGAL_QUERY_PII_OVERSEAS.md) §10 |
| H-7 | 장애 정보 처리 근거 · 암호문 국외 보관 · 앱 메모리 경유 해석 | 안 (a) 추천 상태 | 법무 | 배포 전 | [PII_DOMESTIC_STORAGE.md](PII_DOMESTIC_STORAGE.md) §7 #1 ~ #3 |
| H-8 | 국내 DB 공급자 · 견적 | 미정 | 경영지원 | 배포 전 | 같은 문서 §7 #4 |
| H-9 | Render plan ID 확인(A-5) · Docker build arg(A-6) | `standard` 등 옛 ID | 운영 | 배포 전 | [PROD_DEPLOYMENT_PLAN.md](PROD_DEPLOYMENT_PLAN.md) A-5 · A-6 |
| H-10 | Gotenberg + H2Orestart 이미지(A-7) | 없으면 preflight FAIL | 개발 | 배포 전 | 같은 문서 A-7 |
| H-11 | DB 덤프 실물(버킷 · 쓰기 키 · age 키 쌍) · Workspace Pro($25/월) · Keycloak 도메인(A-8) | 스크립트만 있음 | 개발 + 사람(비용) | 배포 전 | 같은 문서 A-8 |
| H-12 | PostGIS 사용 여부 | 꺼짐(기본 프로필) | 사용자 | 배포 전(한 번만) | 같은 문서 §남은 일 |
| H-13 | 비밀 보관소(Vault 등) 도입 | Render `sync: false` · 환경 파일 600 | 사용자 | 나중 | 같은 문서 §보안 · 보관 |
| H-14 | 운영 Keycloak `field-app` redirect 추가 | 저장소 export 만 바뀜 | 사용자 · 운영 | 배포 전 | `deploy/keycloak/README.md` §4 · [CI_BUILD_DEPLOY.md](CI_BUILD_DEPLOY.md) 묶음 D |
| H-15 | 더존 FX 계정 코드 · 상대 계정 · 평가 대상(원통화 전액 vs 미수 잔액) | 매핑 표 비어 있음 · 전액 기준 | 회계 담당 | 배포 전 | `V0081` · `V0082` 주석 · [prompt_bible/08_CST.md](prompt_bible/08_CST.md) |
| H-16 | 더존 전표 실제 어댑터 | 스텁 · 운영 가드 없음 | 개발 + 회계 | 배포 전 | [PROD_DEPLOYMENT_PLAN.md](PROD_DEPLOYMENT_PLAN.md) §빈 곳 4 |
| H-17 | 결함 계보 점수 식(설계 4항 vs 구현 3항) | 3항(위치 0.5 · 좌표 0.3 · 크기 0.2) | 사용자 · 설계 | 나중 | [DEFECT_LINEAGE_RULES.md](DEFECT_LINEAGE_RULES.md) §사람 결정 |
| H-18 | 연 단위 진행성 기준(폭 0.050 mm/년 · 길이 100 mm/년) | "⚠️ 미확인" 표시로 계산 | 책임기술자 | 배포 전 | 같은 문서 |
| H-19 | RECURRED 옛 기록 처리 · 웹(erp-web) 회차 매칭 화면 | 읽기만 · Flutter 만 있음 | 사용자 | 나중 | 같은 문서 |
| H-20 | 점검 주기 규칙 승인(`approved_by`) · 반기 근사 · 비고 8 · 9의2 · 12 · 최초 기한 | 지금 값으로 계산 · 승인 API 없음 | QA · 법무 | 배포 전 | [INSPECTION_CYCLE_RULES.md](INSPECTION_CYCLE_RULES.md) §사람 확인 1 ~ 7 |
| H-21 | 드론 150 m 이상 승인 고도 · 기준면 · 반복 승인 기간 · 야간/육안 밖 · 공역 지도 | 150 m 이상 차단 · 사람이 판단 | 사용자 · 드론 담당 | 나중 | [DRONE_FLIGHT_RULES.md](DRONE_FLIGHT_RULES.md) §사람 확인 1 ~ 5 |
| H-22 | 표준사업장 상시근로자 산정 · 최저임금 적용 제외 해석 · 고시 번호 · 2019 전 값 · 조종자 증명 유효기간 · 중증 2배 | 지금 값으로 계산 | 경영지원 · 법무 | 배포 전 | [STANDARD_WORKPLACE_RULES.md](STANDARD_WORKPLACE_RULES.md) §사람 확인 1 ~ 6 |
| H-23 | `GET …/evm` 이 조회마다 스냅샷 UPSERT 하는 것 유지 여부 · 부하 회귀를 CI 에 넣을지 | 유지 · CI 제외 | CST 담당 · 사용자 | 나중 | [PERFORMANCE_BASELINE_20261204.md](PERFORMANCE_BASELINE_20261204.md) §남은 일 |
| H-24 | Maven Central 429 지속 시 Google 미러 사용(공급망 정책) | 재시도 3겹만 | 사용자 | 나중 | [CI_BUILD_DEPLOY.md](CI_BUILD_DEPLOY.md) 묶음 Y1 |
| H-25 | 직원 화면 틀 SafeArea(`shell.dart`) · 넓은 화면 기준 900 → 840 dp · dev Keycloak 내려받기 승인 · Galaxy Tab 재점검 | 포털만 고침 · 900 dp | 사용자 · 조정자 | 나중 | [ANDROID_E2E_CHECK_20261204.md](ANDROID_E2E_CHECK_20261204.md) §사람 결정 1 ~ 4 |
| H-26 | en · vi 번역 원어민 확인 | 전부 `NEEDS_REVIEW` | 원어민 검토자 | 배포 전(해외 사용자에게 열기 전) | [I18N.md](../apps/erp_flutter/docs/I18N.md) §현황 · 포털 절 |
| H-27 | 표 검색 칸 보이는 label · 데스크톱 버튼 밀도(40 px vs 48 dp) · 실제 낭독기 확인 | placeholder 만 · compact | 사용자 | 나중 | [ACCESSIBILITY_WCAG.md](ACCESSIBILITY_WCAG.md) §남은 문제 |
| H-28 | erp-web 삭제 PR 승인자(제품 책임) | erp-web 유지 · 남은 M 4건 | 제품 책임 | 나중 | [ERP_WEB_TO_FLUTTER.md](ERP_WEB_TO_FLUTTER.md) §결론 1 |
| H-29 | 선금(advance payment) 기능 | 만들지 않음 | 현장 확인 | 나중 | [PROMPT_BIBLE.md](PROMPT_BIBLE.md) §5-9 #6 |
| H-30 | 거래처 묶음(bank_line → BP) | 없음 | 사용자 | 나중 | README §4-18 "남은 것" |
| H-31 | Render 데모 유료 plan(standard 2 GB) · Blueprint 연결 · `DEMO_PASSWORD` | PR #2 옛 설명의 결정 항목 | 사용자(비용) | 데모 갱신 때 | PR #2 설명(2026-11-29) |

## 근거

- 조상 관계: `git merge-base --is-ancestor feat/cst-billing-collection feat/kotlin-flutter` 참 · `git merge-base master feat/kotlin-flutter` = `a2bfdc7` = `master`.
- 원격 상태: `git ls-remote origin` — `refs/pull/1/head` `4271509` · `refs/pull/2/head` `bcff4e4`(작성 중 push 됨, 그 전 `342a24e`).
- 마이그레이션 파일 목록: `git ls-files | grep -E 'V00(5[2-9]|[6-8][0-9])__'`. 기존 파일 변경 없음: `git diff --name-status master..feat/kotlin-flutter` 에 V0051 이하 없음.
- 빈 번호 근거: README §2-1(V0059 · V0070 · V0084), `bcff4e4` merge 의 `8de51bd` commit 메시지(V0086 미사용). V0085 는 기록을 찾지 못했다.
- 기준선 갱신 명령: `apps/erp-server/build.gradle.kts` 55행 `providers.gradleProperty("updateMigrationBaseline")`.
- V0080 안전장치 · 우회 순서: SQL 머리 주석.
- CI: run `47312466945`(pull_request, `342a24e`) 4 job success. `bcff4e4` run `47320405929` · `47320393592` 실행 중.
- 저장소 설정: `gh repo view` — 기본 `master` · `deleteBranchOnMerge=false` · 보호 규칙 없음(HTTP 404).

## 한 줄 요약

#1 을 merge commit 으로 먼저 넣고 #2 를 merge commit 으로 넣으며(squash 금지), 기준선은 병합 뒤 배포 직전에 사람이 V0083 까지 올리고(+30행 · −0행), 운영 배포는 운영안 A 체크리스트 · 법무 회신 · PII 키 · 더존 매핑 · preflight 가 끝난 뒤에 한다.
