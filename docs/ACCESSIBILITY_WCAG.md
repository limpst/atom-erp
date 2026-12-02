# Flutter 화면 접근성 점검 — WCAG 2.2 AA (2026-12-03)

## 배경
- 에이톰은 장애인 표준사업장이다. 직원 중 장애가 있는 사람이 ERP 화면을 직접 쓴다.
- 그래서 `apps/erp_flutter`(web + Android) 전 화면을 WCAG 2.2 AA 기준으로 점검했다.
- 대상: 메뉴 화면 40개(상세 화면 4개 포함) · 공용 위젯 · theme. 고객 포털 4개는 같은 공용 위젯을 쓴다.
- 전제: 다른 작업자가 같은 Flutter 를 동시에 고친다. 그래서 공용 위젯 · theme 에서 고치고, 화면 파일은 Semantics · tooltip 같은 한 줄만 바꿨다.
- 시험은 합성 데이터 · 가짜 서버(FakeServer)로 돌린다. 실제 화면 낭독기(TalkBack · NVDA) 확인은 아직 하지 않았다.

## 현황
| 항목 | 상태 |
|---|---|
| 기준 항목 | WCAG 2.2 A · AA 55개(4.1.1 은 2.2 에서 삭제). 해당 없음 8개(1.2 미디어 5 · 1.4.2 · 2.5.4 · 3.2.6) → 47개 점검 |
| 결과 | 통과 27 · 수정 15 · 부분 4 · 남음 1 (아래 표) |
| 시험 | `test/a11y_wcag_test.dart` 29개 · 공용 도우미 `test/a11y_helpers.dart` |
| 공용 부품 | `lib/widgets/a11y.dart` — 대비 계산 · 대비 보정 · 본문 건너뛰기 링크 |
| 남은 것 | 실제 화면 낭독기 확인 · web 표 role · 검색 칸 보이는 label · 글자 간격 덮어쓰기 · dev 사용자 선택의 문맥 바뀜 |

## 용어 정리
| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| WCAG 2.2 | 웹 접근성 국제 기준(W3C, 2023). 기준 항목마다 A · AA · AAA 등급 | 더블유캐그 이점이 |
| AA | 법 · 공공 조달이 보통 요구하는 등급. A 와 AA 항목을 모두 지켜야 한다 | 더블 에이 |
| contrast ratio | 글자 색과 배경 색의 밝기 비율. 1(같은 색) ~ 21(검정/흰색) | 콘트라스트 레이쇼 |
| relative luminance | 색의 밝기를 사람 눈 기준으로 0~1 로 바꾼 값. 대비 계산에 쓴다 | 렐러티브 루미넌스 |
| Semantics | Flutter 가 화면 낭독기에 넘기는 이름 · 역할 · 상태 정보 | 시맨틱스 |
| screen reader | 화면 글자를 소리로 읽는 프로그램(TalkBack · NVDA · VoiceOver) | 스크린 리더 |
| tap target | 손가락으로 누를 수 있는 영역의 크기 | 탭 타깃 |
| dp | 기기 밀도와 상관없는 길이 단위. 48dp ≈ 9mm | 디피 |
| textScaler | 기기 글자 크기 설정. 2.0 = 200 % | 텍스트 스케일러 |
| focus | 키보드 입력을 받을 위젯. Tab 으로 옮긴다 | 포커스 |
| skip link | 메뉴를 건너뛰고 본문으로 가는 첫 Tab 버튼 | 스킵 링크 |
| live region | 내용이 바뀌면 화면 낭독기가 바로 읽는 영역 | 라이브 리전 |
| guideline(Flutter) | `flutter_test` 의 자동 점검(터치 48dp · 라벨 · 글자 대비) | 가이드라인 |

## 결론
- 공용 위젯 · theme 를 고쳐 전 화면이 한 번에 좋아졌다. 화면 파일 수정은 Semantics · tooltip · isExpanded 같은 작은 줄이다(7개 파일).
- 대비: 밝은 · 어두운 theme 모두 글자 4.5:1, 그래픽 3:1 을 색 값으로 계산해 시험한다. 예전 상태 배지(초록 · 주황)와 메뉴 묶음 제목은 4.5:1 이 안 됐다. 지금은 된다.
- 글자 200 %: 메뉴 화면 40개를 폭 1400 · 420 · 320 px 에서 그려도 넘침이 없다. 예전에는 3개 화면이 넘쳤다.
- 터치 대상: 터치 기기에서 버튼 · 누르는 행이 48dp 이상, 표 머리는 높이 48dp 다. 예전에는 버튼이 40dp, 표 머리 높이가 약 20dp 였다(compact 밀도 때문).
- 키보드: 첫 Tab 에 "본문으로 건너뛰기"가 나온다. 메뉴 · 표 머리 정렬 · 도면 핀 찍기가 키보드로 된다.
- 화면 낭독기: 표 머리는 "번호 열, 오름차순 정렬됨", 차트는 요약 문장, 도면 핀은 "결함 핀 CRK-0001 · 전송 대기, 위치 u 0.25, v 0.50" 으로 읽힌다.
- 부분 · 남음 5개 항목(1.3.1 · 1.4.12 · 3.2.2 · 3.3.2 · 3.3.4)과 실제 낭독기 확인이 남았다. 아래 "남은 문제" 에 적었다.

## 근거 — 기준 항목별 결과
결과 칸: 통과 = 고치지 않아도 맞음 · 수정 = 이번에 고쳐서 맞음 · 부분 · 남음 = 아직 다 맞지 않음 · 해당 없음.

### 1. 인식 (Perceivable)
| 기준 | 이름 | 등급 | 점검 방법 | 결과 | 근거 |
|---|---|---|---|---|---|
| 1.1.1 | Non-text Content | A | 아이콘 버튼 · 차트 · 도면 · 사진의 대체 글자 | 수정 | IconButton 전부 tooltip(원본 검사 시험) · `LineChart` 요약 Semantics · 핀 `PinPainter.semanticsBuilder` · `Image.memory(semanticLabel)` 2곳 |
| 1.2.1~1.2.5 | Audio · Video | A · AA | 소리 · 영상 콘텐츠 유무 | 해당 없음 | 앱에 소리 · 영상이 없다 |
| 1.3.1 | Info and Relationships | A | 제목 · 표 머리 · 메뉴 묶음이 구조로 전달되나 | 부분 | `PageScaffold` · `Section` 제목과 메뉴 묶음에 `Semantics(header)`, 표 머리 이름 · 정렬 상태, 빈 동작 열 이름 "동작". web 접근성 트리의 table role 은 실제 낭독기로 확인 전 |
| 1.3.2 | Meaningful Sequence | A | 읽는 순서 = 보이는 순서 | 통과 | ReadingOrderTraversalPolicy 기본, Tab 시험 |
| 1.3.3 | Sensory Characteristics | A | "주황 핀" 처럼 색 · 모양만으로 안내하나 | 통과 | 핀 범례에 상태 글자, 결함 표에 상태 칸 |
| 1.3.4 | Orientation | AA | 가로 · 세로 고정 여부 | 통과 | AndroidManifest · 코드에 방향 고정 없음 |
| 1.3.5 | Identify Input Purpose | AA | 개인 정보 입력 칸 | 통과 | 앱 안 입력은 업무 값. 로그인은 Keycloak 화면 |
| 1.4.1 | Use of Color | A | 색만으로 뜻을 전하는 곳 | 수정 | 도면 핀 Semantics 에 상태 글자, 차트 계열마다 점 모양 5종(●■▲◆✕), 배지는 글자 포함 |
| 1.4.2 | Audio Control | A | 자동 재생 소리 | 해당 없음 | 소리 없음 |
| 1.4.3 | Contrast (Minimum) | AA | 글자/배경 4.5:1 — 색 값으로 계산 | 수정 | 상태 색 `toneColorOf` 를 theme 밝기별로(초록 2E7D32→1B5E20/81C784, 주황 B26A00→8A4B00/FFB74D, 회색 outline→onSurfaceVariant), 메뉴 묶음 제목, 오류 SnackBar(error/onError), AI 박스 라벨 `onColor` · 시험 "테마 light/dark" |
| 1.4.4 | Resize Text | AA | textScaler 2.0 으로 전 화면 pump · 넘침 예외 | 수정 | 드롭다운 3곳 `isExpanded`, 영업 보드 필터 Row→Wrap, 도면 도구 줄 Row→Wrap, `KvList` 이름 칸 Flexible · 시험 "글자 200 %" 3폭 |
| 1.4.5 | Images of Text | AA | 글자를 그림으로 | 통과 | 글자 그림 없음(차트 눈금도 글자로 그림) |
| 1.4.10 | Reflow | AA | 폭 320px 에서 가로 스크롤 없이 | 통과 | 320px · 200 % 시험. 데이터 표는 2차원 내용이라 가로 스크롤 예외 |
| 1.4.11 | Non-text Contrast | AA | 입력 칸 테두리 · 차트 선 · 핀 3:1 | 수정 | 차트 선 `ensureContrast`(배경 대비 3:1 자동 보정), 핀 검정 · 흰 이중 테두리, outline 3:1 시험 |
| 1.4.12 | Text Spacing | AA | 사용자 글자 간격 덮어쓰기 | 남음 | Flutter web 은 사용자 CSS 를 받지 않는다(플랫폼 한계). 글자 200 % 는 됨 |
| 1.4.13 | Content on Hover or Focus | AA | tooltip 이 가려지거나 사라지나 | 통과 | Flutter Tooltip: 마우스를 올려도 유지 · Esc 로 닫힘 |

### 2. 운용 (Operable)
| 기준 | 이름 | 등급 | 점검 방법 | 결과 | 근거 |
|---|---|---|---|---|---|
| 2.1.1 | Keyboard | A | Tab · Enter · Space 로 메뉴 · 정렬 · 핀 | 수정 | 표 머리 Semantics 버튼 + InkWell(Enter/Space), 도면 "좌표로 핀 찍기" 버튼 · 시험 "표 머리 정렬을 키보드로" · "사이드 메뉴를 키보드로" |
| 2.1.2 | No Keyboard Trap | A | Tab 이 한 곳에 갇히나 | 통과 | 대화상자는 Esc 로 닫힘, 건너뛰기 틀은 focus scope 를 만들지 않는다 |
| 2.1.4 | Character Key Shortcuts | A | 글자 한 개 단축키 | 통과 | 없음. 새 화면이 단축키를 넣으면 끄기 · 바꾸기 또는 focus 있을 때만 |
| 2.2.1 | Timing Adjustable | A | 시간 제한 | 통과 | 사용자 입력 시간 제한 없음. FLD 30초 자동 동기화는 입력을 막지 않는다 |
| 2.2.2 | Pause, Stop, Hide | A | 움직이는 내용 | 통과 | 불러오는 중 표시만 |
| 2.3.1 | Three Flashes | A | 깜빡임 | 통과 | 없음 |
| 2.4.1 | Bypass Blocks | A | 메뉴 30여 항목 건너뛰기 | 수정 | `SkipLinkFrame`(첫 Tab, focus 때만 보임) · 시험 "첫 Tab = 본문으로 건너뛰기" |
| 2.4.2 | Page Titled | A | 브라우저 탭 제목 | 수정 | `Title` = "메뉴 이름 — 에이톰 ERP"(`pageTitleFor`) · 시험 "화면 제목" |
| 2.4.3 | Focus Order | A | Tab 순서 = 읽는 순서 | 통과 | 건너뛰기 → 메뉴 → 상단 → 본문 |
| 2.4.4 | Link Purpose | A | 버튼 · 링크 글자 | 통과 | 모두 동사 글자 또는 tooltip |
| 2.4.5 | Multiple Ways | AA | 화면에 가는 길 2개 이상 | 통과 | 사이드 메뉴 · 대시보드 바로가기 · 내 할 일 |
| 2.4.6 | Headings and Labels | AA | 제목 · 입력 칸 label | 수정 | 화면 · 섹션 제목 header, 입력 칸 labelText, 필수 " *" |
| 2.4.7 | Focus Visible | AA | focus 표시 | 수정 | theme `focusColor` = primary 24 %(기본 회색 12 % 보다 진함) |
| 2.4.11 | Focus Not Obscured (Minimum) | AA | 고정 머리 · 아래 띠가 focus 를 다 가리나 | 통과 | 고정 겹침 없음(상단 줄은 Column, 본문 위에 겹치지 않음). SnackBar 는 아래 띠만 잠시 가린다 |
| 2.5.1 | Pointer Gestures | A | 두 손가락 확대 대체 | 통과 | 확대 · 축소 · 처음 크기 버튼(이미 있음) |
| 2.5.2 | Pointer Cancellation | A | 누르는 순간 실행되나 | 통과 | 모두 손을 뗄 때(onTap · onTapUp) |
| 2.5.3 | Label in Name | A | 보이는 글자가 이름에 들어 있나 | 통과 | 표 머리 "번호" → "번호 열" |
| 2.5.4 | Motion Actuation | A | 흔들기 등 동작 입력 | 해당 없음 | 없음 |
| 2.5.7 | Dragging Movements | AA | 끌기만으로 되는 기능 | 수정 | 도면 확대 상태 이동에 화살표 버튼 4개 · 핀은 누르기 또는 좌표 입력. 영업 보드 단계 이동은 원래 버튼 · 시험 "도면" |
| 2.5.8 | Target Size (Minimum) | AA | 24px 이상(이 앱 목표 48dp) | 수정 | theme `adaptivePlatformDensity` + `padded`(터치 48dp, 데스크톱 마우스 40px), 표 머리 높이 48(폭은 열 이름 글자 폭 ≥ 24px + 열 간격 20px — 표 폭을 바꾸지 않으려고 폭은 늘리지 않음) · 누르는 행 높이 48, 사용자 선택 isDense 해제 · Flutter guideline 시험 10화면 + 어두운 테마. 예외: `KvList` 값(본문 속 글자), AI 박스(같은 기능의 표 행이 있음) |

### 3. 이해 (Understandable)
| 기준 | 이름 | 등급 | 점검 방법 | 결과 | 근거 |
|---|---|---|---|---|---|
| 3.1.1 | Language of Page | A | 문서 언어 | 통과 | `web/index.html` `lang="ko"` |
| 3.1.2 | Language of Parts | AA | 다른 언어 부분 | 통과 | 영어는 기술 용어 · 코드(예외 대상) |
| 3.2.1 | On Focus | A | focus 만으로 화면이 바뀌나 | 통과 | 없음 |
| 3.2.2 | On Input | A | 값을 고르면 화면이 바뀌나 | 부분 | 필터 드롭다운은 같은 화면만 다시 읽음. dev 사용자 선택은 고르면 바로 화면 이동(dev 전용) |
| 3.2.3 | Consistent Navigation | AA | 메뉴 위치 · 순서 | 통과 | 공용 `AppShell` |
| 3.2.4 | Consistent Identification | AA | 같은 기능 = 같은 이름 | 통과 | 공용 배지 · 버튼 글자 |
| 3.2.6 | Consistent Help | A | 도움 위치 | 해당 없음 | 앱 안 도움 기능 없음. 넣을 때는 모든 화면 같은 자리 |
| 3.3.1 | Error Identification | A | 입력 오류를 글자로 | 수정 | 대화상자 오류 글자에 live region, 서버 오류는 `ProblemBox` · SnackBar(코드 + 설명) |
| 3.3.2 | Labels or Instructions | A | 입력 칸 label | 부분 | 대화상자 칸은 labelText. 표 검색 칸은 placeholder("검색(모든 칸)")만 |
| 3.3.3 | Error Suggestion | AA | 고치는 방법 안내 | 통과 | "… 을(를) 입력하세요" · "… 은(는) 숫자" · 서버 detail |
| 3.3.4 | Error Prevention (Legal, Financial, Data) | AA | 되돌릴 수 없는 결재 · 금액 | 부분 | 확인 대화상자 · 서버 4-eyes · ETag. 화면마다 확인 단계는 전수 점검 전 |
| 3.3.7 | Redundant Entry | A | 같은 값 다시 입력 | 통과 | 수정 대화상자는 기존 값을 채워 연다(좌표 입력 0.5 기본값 포함) |
| 3.3.8 | Accessible Authentication (Minimum) | AA | 기억 · 퍼즐 로그인 | 통과 | Keycloak OIDC(비밀번호 관리자 · 붙여넣기 가능, CAPTCHA 없음). 운영 테마는 확인 필요 |

### 4. 견고 (Robust)
| 기준 | 이름 | 등급 | 점검 방법 | 결과 | 근거 |
|---|---|---|---|---|---|
| 4.1.2 | Name, Role, Value | A | 컨트롤 이름 · 역할 · 상태 | 수정 | IconButton tooltip 전수(원본 검사 시험), 표 머리 button + value, AI 박스 button + selected, Flutter `labeledTapTargetGuideline` 통과 |
| 4.1.3 | Status Messages | AA | 상태 메시지를 낭독기가 읽나 | 수정 | 표 검색 결과 수 live region, SnackBar(프레임워크 live region), 대화상자 오류 live region |

### 새 화면 (부모 작업)
| 화면 | 결과 | 근거 |
|---|---|---|
| 균열 라벨링 작업 `/aip/labeling` · 라벨 검수 `/aip/label-review` | 통과(시험) · 남음 1 | 한 화면에 한 단계(위치 → 유형 → 확신도 → 확인). 버튼 높이 56 · 폭 160 이상(2.5.8). 박스는 끌지 않고 두 번 눌러 만들고, 좌표 숫자 입력도 있다(2.5.7 · 2.1.1). 단축키 1~6 · Q W E · N 은 끌 수 있다(2.1.4), Ctrl+Enter · Esc · Delete 는 늘 켜짐. 안내 문장 live region(4.1.3). 사진 위 박스는 흰 테두리 + 진한 선 두 겹(1.4.11). 휴식 알림 50분(설정 `atom.aip.labeling.break-every-minutes`). 시험 `test/labeling_workplace_test.dart`: 키보드만으로 제출 · 글자 200 % · 폭 400 넘침 없음 · `androidTapTargetGuideline` · `labeledTapTargetGuideline` · `textContrastGuideline`(밝은 · 어두운). 남음: 사진 속 균열은 시각 작업이라 전맹 사용자는 할 수 없다 — 저시력 · 지체 · 청각 장애 대상으로 설계 |
| 표준사업장 고용 지표 `/hrq/standard-workplace` | 통과(시험) | 판정은 색 배지 + 글자(충족 · 미달 · 판단 불가)로 표시(1.4.1). 요건 한 줄은 Semantics 한 문장으로 읽힌다(1.3.1). 차트는 `LineChart` 요약 문장 + 표 대체(1.1.1). 명단 열기 전 확인 대화상자. 시험: 글자 200 % 넘침 없음 · ⚠️ 확인 필요 표시 · 명단은 확인 뒤에만 조회 |

## 근거 — 계산 · 시험
- 대비 공식: `L = 0.2126 R + 0.7152 G + 0.0722 B`(sRGB 선형화 뒤), 비율 `(L1 + 0.05) / (L2 + 0.05)`. 반투명 배경은 아래 색 위에 합성한 뒤 계산한다(`blendOver`). 공식 확인: 검정/흰색 21.00, #767676/흰색 4.54.
- 고치기 전 측정(흰 배경 기준 배지 = 같은 색 12 % 배경): 초록 2E7D32 4.36 · 주황 B26A00 3.65 · 어두운 테마 초록 2.89. 기준 4.5 미달.
- 고친 뒤: 밝은 초록 1B5E20 6.53 · 밝은 주황 8A4B00 5.66 · 어두운 초록 81C784 6.48 · 어두운 주황 FFB74D 7.40.
- Flutter guideline 첫 점검(고치기 전, 40화면 × 2폭): 터치 대상 실패 43건(버튼 40dp) · 글자 대비 실패 74건(메뉴 묶음 제목 4.27, DEV 배지) · 넘침 3화면. 고친 뒤 시험 대상 화면 0건.

| 시험(`test/a11y_wcag_test.dart`) | 기준 |
|---|---|
| 대비 — 계산식 · 테마 light · 테마 dark · 도면 핀 · AI 박스 라벨 | 1.4.3 · 1.4.11 · 2.4.7 |
| 글자 200 % — 40화면 × 1400 · 420 · 320 px, 공용 부품 360 px | 1.4.4 · 1.4.10 |
| guideline 10화면 + 어두운 테마 2화면 | 2.5.8 · 4.1.2 · 1.4.3 |
| 첫 Tab 건너뛰기 · 표 머리 키보드 정렬 · 사이드 메뉴 키보드 | 2.4.1 · 2.1.1 · 2.4.3 |
| 차트 요약 · 도면(핀 글자 · 화살표 이동 · 좌표 핀) · 현장 화면 핀 상태 | 1.1.1 · 1.4.1 · 2.5.7 · 2.1.1 |
| IconButton tooltip 원본 검사 · 화면 제목 · 테마 터치 대상 | 4.1.2 · 2.4.2 · 2.5.8 |

새 화면 시험은 `test/a11y_helpers.dart` 를 쓴다: `expectTextContrast` · `expectGraphicContrast` · `setTextScale(t, 2.0)` · `expectA11yGuidelines(t)` · `semanticsLabelsUnder(t, finder)` · `tabTimes(t, n)`.

## 새 화면을 만들 때 지킬 것
1. 색은 `toneColor(context, Tone.x)` 또는 colorScheme 만 쓴다. 하드코딩 색 위 글자는 `onColor(bg)`, 그래픽은 `ensureContrast(c, bg)`.
2. 아이콘만 있는 버튼은 tooltip 필수(원본 검사 시험이 잡는다).
3. 화면 틀은 `PageScaffold` · `Section`(제목이 header 가 된다), 표는 `DataTableView`.
4. CustomPaint(차트 · 그림)는 Semantics 요약 또는 `semanticsBuilder` 를 준다.
5. 끌기 · 두 손가락 동작에는 버튼 대체를 둔다. 글자 한 개 단축키는 끌 수 있게 한다(2.1.4).
6. 시험에 `setTextScale(t, 2.0)` 넘침 검사와 `expectA11yGuidelines(t)` 를 넣는다.

## 남은 문제
| 항목 | 기준 | 이유 · 다음 행동 |
|---|---|---|
| 실제 화면 낭독기 확인 | 전체 | TalkBack(Android) · NVDA(web)로 사람이 확인해야 한다. 자동 시험은 Semantics 트리까지만 본다 |
| web 표 role | 1.3.1 | Flutter web 이 DataTable 을 table role 로 내보내는지 낭독기로 확인 필요 |
| 표 검색 칸 label | 3.3.2 | placeholder 만 있다. 보이는 label 을 넣으면 모든 표 높이가 바뀌어 다른 작업과 겹친다 — 사람 결정 |
| 글자 간격 덮어쓰기 | 1.4.12 | Flutter web 이 사용자 CSS 를 받지 않는다(플랫폼 한계) |
| dev 사용자 선택 | 3.2.2 | 고르면 바로 화면 이동. dev 전용이라 운영(OIDC)에는 없다 |
| 결재 확인 단계 전수 | 3.3.4 | 화면마다 확인 대화상자 유무를 표로 점검해야 한다 |
| 데스크톱 마우스 밀도 | 2.5.8 | 데스크톱 브라우저는 compact(버튼 40px). AA 최소 24px 는 넘지만 48dp 목표와 다르다 — 사람 결정 |

## 한 줄 요약
공용 위젯 · theme 를 고쳐 Flutter 전 화면이 대비 · 글자 200 % · 터치 48dp · 키보드 · 화면 낭독기 기준을 자동 시험으로 지키고, 실제 낭독기 확인 등 5개 항목이 남았다.
