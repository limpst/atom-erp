import 'dart:collection';

import 'app_locale.dart';
import 'code_labels_table.dart';

export 'code_labels_table.dart' show codeLabelOf;

/// 코드값 → 표시 이름 표(lib/api/labels.dart) — 2026-12-03 묶음 R. docs/I18N.md "코드 라벨".
///
/// 예전 모양(`const xLabel = <String, String>{...}`)과 같이 쓴다: `xLabel[code]` · `lbl(xLabel, code)` · `.keys` · `.entries` ·
/// `{...xLabel}` · const 입력 칸 `options: xLabel`. 값만 현재 화면 언어([AppLocale])를 따른다.
/// - [ko] = 한국어 원본(코드 순서 · 키 목록도 이것). ARB `lbl…` 키의 ko 값과 같아야 한다(test/l10n_codes_test.dart).
/// - ko 화면은 [ko] 를 그대로 돌려준다(기존 결과와 문자 단위로 같음).
/// - en · vi 화면은 ARB 번역([codeLabelOf]), 번역 표에 없으면 [ko].
/// 읽기 전용이다.
class LabelMap with MapMixin<String, String> {
  const LabelMap(this.table, this.ko);

  /// labels.dart 의 표 이름(ARB 키 찾기용)
  final String table;

  /// 한국어 원본
  final Map<String, String> ko;

  @override
  String? operator [](Object? key) {
    final k = ko[key];
    if (k == null || AppLocale.isKo) return k;
    return codeLabelOf(AppLocale.strings, table, key as String) ?? k;
  }

  @override
  Iterable<String> get keys => ko.keys;

  @override
  int get length => ko.length;

  @override
  bool get isEmpty => ko.isEmpty;

  @override
  bool containsKey(Object? key) => ko.containsKey(key);

  @override
  void operator []=(String key, String value) => throw UnsupportedError('LabelMap($table) 은 읽기 전용');

  @override
  void clear() => throw UnsupportedError('LabelMap($table) 은 읽기 전용');

  @override
  String? remove(Object? key) => throw UnsupportedError('LabelMap($table) 은 읽기 전용');
}
