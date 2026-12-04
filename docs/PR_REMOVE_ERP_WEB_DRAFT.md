<!--
PR 설명 초안 — React apps/erp-web 삭제 (묶음 AI, 2026-12-04).
브랜치: chore/remove-erp-web (feat/kotlin-flutter 묶음 AI commit 에서 갈라짐). push · PR 생성은 조정자 · 사람이 정한다.
제목 제안: chore: React erp-web 삭제 — 화면은 Flutter(web · Android) 하나로
조정자가 "--- 본문 시작 ---" 부터 "--- 본문 끝 ---" 까지를 PR 설명에 붙인다. 이 주석은 붙이지 않는다.
**아래 "머지 전에 남은 조건" 이 모두 ☑ 가 될 때까지 Draft 로 둔다.**
-->

--- 본문 시작 ---

## 배경
- 화면이 두 벌이었다. React `apps/erp-web` 과 Flutter `apps/erp_flutter`(web + Android)다.
- 두 앱은 같은 서버 API(`/api/v1/**`)를 부른다. 같은 기능을 두 번 고치는 비용이 든다.
- 2026-12-03 부터 새 기능은 Flutter 에만 넣었다. erp-web 은 버그 수정만 했다.
- Render 데모 · 운영 이미지는 이미 Flutter web 만 빌드해 서빙한다(`deploy/render/Dockerfile` · `Dockerfile.prod`).
- 근거 대조표: `docs/ERP_WEB_TO_FLUTTER.md`(2026-12-04 묶음 AI 재점검).

## 현황
| 항목 | 상태 |
|---|---|
| 화면 경로 | erp-web 경로 전부 Flutter 에 있다(미수 · 독촉 포함, 묶음 T) |
| 보안 버튼(4-eyes · SoD · role gate) | 묶음 AI 에서 Flutter 에 채움. 모듈 14개 |
| M 항목 | 원장 필터 · 예약 달력 · Android 파일 저장 채움. **RPT 앵커 오버레이 · HRQ 예측 차트 계단/표식 남음** |
| 시험 | Flutter `flutter test` 643 통과 · 6 건너뜀(live 서버). erp-web vitest 18파일의 모듈 14개 모두 Flutter 시험 있음 |
| E2E | erp-web Playwright 9개 시나리오를 Flutter web 으로 **아직 안 돌림** |
| 배포 | Render 데모 · 운영 이미지 = Flutter web 만. 이 PR 은 배포 파일에서 prune 경로만 지운다 |

## 용어 정리
| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| erp-web | React 웹 화면 앱 `apps/erp-web`. 이 PR 이 지운다 | 이알피 웹 |
| Keycloak 클라이언트 `erp-web` | Keycloak 에 등록된 공개 PKCE 클라이언트 이름. Flutter web 도 이 이름으로 로그인한다. **지우지 않는다** | 이알피 웹 클라이언트 |
| role gate | 역할이 없으면 버튼 · 화면을 숨기는 것 | 롤 게이트 |
| 4-eyes | 만든 사람과 승인하는 사람이 달라야 하는 규칙 | 포 아이즈 |
| SoD | Segregation of Duties. 본인 건 처리 금지 | 에스오디 |
| vitest · Playwright | erp-web 의 단위 · E2E 시험 도구. 이 PR 로 함께 사라진다 | 바이테스트 · 플레이라이트 |

## 결론
- 이 PR 은 `apps/erp-web` 전체와 CI · Dependabot · Docker 의 erp-web 참조를 지운다. 서버 코드 · API · 마이그레이션은 바꾸지 않는다.
- **머지 전에 남은 조건이 있다**(아래). 그때까지 Draft 다.

### 머지 전에 남은 조건
- ☐ RPT 앵커 오버레이(M) · RPT 등급 트리 펼침(S) · HRQ 예측 차트 계단 · 최초 미달 표식(M)을 Flutter 에 채운다.
- ☐ erp-web Playwright 시나리오 9개(admin-rates · cst-close · dem · eqp · estimate · fac · fcd-ruleset · fcd · fld)를 Flutter web 으로 한 번 돌려 통과한다(dev 서버 · 합성 시드). 삭제 전에 돌려야 시나리오 원본이 남아 있다.
- ☐ 역할 차이 6곳(자격 승인 · HRQ 월 재오픈 · 타임시트 승인 · 정정 · adjustment · 장비 QR 라벨)을 사람이 정한다. 표: `docs/ERP_WEB_TO_FLUTTER.md` "역할 차이".
- ☐ 승인자 1명(제품 책임)이 승인한다.
- ☑ 보안 S 항목 · 모듈별 시험 · Render/운영 이미지 = Flutter web 만.

### 이 PR 이 바꾸는 것
| 파일 | 바꾼 것 |
|---|---|
| `apps/erp-web/**` | 삭제 |
| `.github/workflows/ci.yml` | `erp-web` vitest · npm audit job 삭제, 머리 주석 |
| `.github/dependabot.yml` | npm(apps/erp-web) 생태계 삭제 |
| `.dockerignore` · `deploy/render/Dockerfile*.dockerignore` | erp-web 경로 줄 삭제 |
| `deploy/render/Dockerfile` · `Dockerfile.prod` | gradle 파일 복사 prune 목록에서 `./apps/erp-web` 삭제 |
| `tools/dep_vuln_inventory.py` | 사용 예에서 erp-web package-lock 삭제(`--npm` 옵션은 남김) |
| `README.md` · `docs/CI_BUILD_DEPLOY.md` · `docs/KOTLIN_MIGRATION.md` · `apps/erp_flutter/README.md` | 실행 방법 · CI 설명을 Flutter 하나로 |
| dev 시드 주석(`DevSeed*.kt`) | dev 사용자 ID 원본 = `apps/erp_flutter/lib/auth/dev_users.dart` |

### 일부러 남긴 것
- Keycloak 클라이언트 이름 `erp-web`(`deploy/keycloak/atom-internal-realm.json`, 서버 시험 · `X-Client-Id` 예시). Flutter web 이 이 클라이언트로 로그인한다. 이름을 바꾸면 realm · 운영 설정을 같이 바꿔야 해서 이 PR 범위가 아니다.
- Flutter 코드 · 시험 주석의 "erp-web 과 같음" 문구. 동작의 출처를 적은 기록이다.
- `docs/prompt_bible/**` · 보안 점검 · 병합 계획 등 지난 문서의 erp-web 언급. 그때 기록이다.

## 근거
- 대조 방법 · 채운 항목 · 남은 항목: `docs/ERP_WEB_TO_FLUTTER.md` "묶음 AI 재점검".
- Flutter 확인: `flutter analyze` 경고 · 오류 0(info 4, 기존 코드) · `flutter test` 643 통과 · 6 건너뜀.
- 서버 Gradle 은 바뀐 코드가 주석뿐이라 다시 돌리지 않았다(CI 가 돈다).
- `erp-web` 문자열이 남은 곳은 위 "일부러 남긴 것" 뿐이다(`grep -rIl erp-web` 확인).

## 한 줄 요약
React erp-web 을 지워 화면을 Flutter 하나로 모으는 PR 이다. 앵커 오버레이 · 예측 차트 · Flutter web E2E · 역할 차이 결정 · 승인자 1명이 남아 그때까지 Draft 로 둔다.

🤖 Generated with [Claude Code](https://claude.com/claude-code)

--- 본문 끝 ---
