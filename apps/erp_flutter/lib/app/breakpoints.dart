/// 화면 폭 기준(dp) — 한 곳에서만 정한다.
///
/// Material 3 window size class: compact < 600 · medium 600–839 · **expanded ≥ 840**.
/// 폭이 [kWideBreakpoint] 이상이면 두 칸 모양(직원 화면 사이드 메뉴 · 고객 포털 NavigationRail ·
/// AI 균열 검토 사진 | 제안 패널)으로 그린다. 그보다 좁으면 drawer · 아래 탭 · 한 줄 쌓기.
///
/// 2026-12-04 사용자 결정(Android 점검 결함 D): 900 → 840. Galaxy Z Fold7 안쪽 화면 가로(896dp)에서도
/// 두 칸이 나온다(세로 807dp 는 medium 이라 한 칸).
library;

const double kWideBreakpoint = 840;

/// [width](dp) 가 두 칸 모양 폭인지
bool isWideWidth(double width) => width >= kWideBreakpoint;
