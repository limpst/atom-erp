import 'dart:collection';

import '../../l10n/l10n.dart';

/// hrq 화면 전용 코드 → 표시 이름 표(2026-12-04 묶음 Y2). docs/I18N.md "옮기는 방법".
///
/// `lib/api/labels.dart` 의 [LabelMap] 과 같이 쓴다: `m[code]` · `.keys` · `.entries` · const 입력 칸 `options: m`.
/// - [ko] = 한국어 원본(코드 순서 · 키 목록도 이것). ko 화면은 [ko] 를 그대로 돌려준다(예전 결과와 문자 단위로 같음).
/// - en · vi 화면은 [tr] 로 ARB `hrq…` 값을 찾고, 없으면 [ko].
/// `code_labels_table.dart`(공유 파일)를 고치지 않으려고 hrq 폴더 안에 따로 둔다. 읽기 전용이다.
class HrqLabelMap with MapMixin<String, String> {
  const HrqLabelMap(this.ko, this.tr);

  /// 한국어 원본
  final Map<String, String> ko;

  /// 코드 → 현재 언어 문구(없으면 null)
  final String? Function(AppLocalizations t, String code) tr;

  @override
  String? operator [](Object? key) {
    final k = ko[key];
    if (k == null || AppLocale.isKo) return k;
    return tr(AppLocale.strings, key as String) ?? k;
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
  void operator []=(String key, String value) => throw UnsupportedError('HrqLabelMap is read-only');

  @override
  void clear() => throw UnsupportedError('HrqLabelMap is read-only');

  @override
  String? remove(Object? key) => throw UnsupportedError('HrqLabelMap is read-only');
}
