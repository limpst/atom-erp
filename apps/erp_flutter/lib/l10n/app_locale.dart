import 'package:flutter/scheduler.dart' show SchedulerPhase;
import 'package:material_ui/material_ui.dart';

import 'app_localizations.dart';

/// 지금 화면 언어(전역 값) — 2026-12-03 묶음 R. docs/I18N.md "전역 언어 값".
///
/// 왜 전역인가: 코드 라벨(`lbl(ptlKindLabel, code)` · `ptlKindLabel[code]`)과 형식 함수(`fmtMoney(v)` · `fmtDateTime(v)` …)는
/// 400 곳 넘게 BuildContext 없이 불린다(표 칸 `fmt:` 콜백 · const 입력 칸 `options:` 등). 호출 모양을 바꾸면 다른 작업자 화면이 모두 바뀐다.
/// 그래서 [LocaleState](lib/app/locale_state.dart)가 언어를 정할 때 여기에도 적고, 이 함수들이 여기를 읽는다.
/// 값은 화면 언어와 언제나 같다(LocaleState 만 바꾼다). 시험은 [set] 으로 바꾸고 끝나면 ko 로 돌린다.
abstract final class AppLocale {
  static const _supported = {'ko', 'en', 'vi'};

  static String _code = 'ko';
  static AppLocalizations? _strings;

  /// 'ko' · 'en' · 'vi'
  static String get languageCode => _code;

  static bool get isKo => _code == 'ko';

  /// 현재 언어의 ARB 문자열(BuildContext 없이)
  static AppLocalizations get strings => _strings ??= lookupAppLocalizations(Locale(_code));

  /// 화면 언어를 적는다. 지원하지 않는 언어는 ko.
  /// [rebuild] 가 참이고 언어가 바뀌었으면 그려진 위젯을 모두 다시 그린다:
  /// 라벨 · 형식 값은 Localizations 에 의존하지 않으므로, const 화면(예: `const PortalHomePage()`)은 저절로 다시 그려지지 않는다.
  static void set(Locale l, {bool rebuild = true}) {
    final c = _supported.contains(l.languageCode) ? l.languageCode : 'ko';
    if (c == _code) return;
    _code = c;
    _strings = null;
    if (rebuild) _rebuildAll();
  }

  static void _rebuildAll() {
    final WidgetsBinding b;
    try {
      b = WidgetsBinding.instance;
    } catch (_) {
      return; // 위젯 없이 도는 단위 시험
    }
    void markAll() {
      void mark(Element e) {
        e.markNeedsBuild();
        e.visitChildren(mark);
      }

      b.rootElement?.visitChildren(mark);
    }

    // 그리는 중(build · layout)에는 표시할 수 없다 → 그 프레임이 끝난 뒤
    final phase = b.schedulerPhase;
    if (phase == SchedulerPhase.idle || phase == SchedulerPhase.postFrameCallbacks) {
      markAll();
    } else {
      b.addPostFrameCallback((_) => markAll());
      b.scheduleFrame();
    }
  }
}
