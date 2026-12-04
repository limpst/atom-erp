import 'dart:convert';
import 'dart:io';

import 'package:erp_flutter/api/i18n_fx_api.dart' show fmtCurrency, minorDigits;
import 'package:erp_flutter/api/labels.dart';
import 'package:erp_flutter/app/locale_state.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/l10n/code_labels.dart' show codeLabelOf;
import 'package:erp_flutter/l10n/formats.dart';
import 'package:erp_flutter/l10n/l10n.dart';
import 'package:erp_flutter/widgets/common.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

/// 묶음 R: 코드 라벨(lib/api/labels.dart → ARB `lbl…`) · 숫자 · 날짜 형식(언어별) · 전역 언어 값([AppLocale])
Map<String, dynamic> _arb(String lang) => (jsonDecode(File('lib/l10n/app_$lang.arb').readAsStringSync()) as Map).cast<String, dynamic>();

AppLocalizations _t(String lang) => lookupAppLocalizations(Locale(lang));

void _use(String lang) => AppLocale.set(Locale(lang), rebuild: false);

/// labels.dart 원본에서 LabelMap 표를 읽는다: 표 이름 → [(코드, ko)]
Map<String, List<(String, String)>> _labelTables() {
  final src = File('lib/api/labels.dart').readAsStringSync();
  final out = <String, List<(String, String)>>{};
  for (final m in RegExp(r"const (\w+) = LabelMap\('(\w+)', \{(.*?)\}\);", dotAll: true).allMatches(src)) {
    if (m[2] != m[1]) throw StateError('LabelMap 첫 인자는 변수 이름과 같아야 한다(ARB 키 찾기): ${m[1]} ≠ ${m[2]}');
    out[m[1]!] = [for (final e in RegExp(r"'([^']*)': '([^']*)'").allMatches(m[3]!)) (e[1]!, e[2]!)];
  }
  return out;
}

// ---------------------------------------------------------------- 묶음 R 전 형식 함수(ko 결과가 문자 단위로 같은지 비교용 원본 사본)
String _oldMoney(Object? v) {
  if (v == null || v == '') return '—';
  final n = v is num ? v : num.tryParse('$v');
  if (n == null) return '$v';
  final neg = n < 0;
  final s = n.abs().round().toString();
  final b = StringBuffer();
  for (var i = 0; i < s.length; i++) {
    if (i > 0 && (s.length - i) % 3 == 0) b.write(',');
    b.write(s[i]);
  }
  return '${neg ? '-' : ''}$b';
}

String _oldNum(Object? v, [int digits = 2]) {
  if (v == null || v == '') return '—';
  final n = v is num ? v : num.tryParse('$v');
  if (n == null) return '$v';
  return n == n.roundToDouble() ? _oldMoney(n) : n.toStringAsFixed(digits);
}

String _oldDateTime(Object? v) {
  if (v == null || v == '') return '—';
  final d = DateTime.tryParse('$v');
  if (d == null) return '$v';
  final l = d.toLocal();
  String two(int x) => x.toString().padLeft(2, '0');
  return '${l.year}-${two(l.month)}-${two(l.day)} ${two(l.hour)}:${two(l.minute)}';
}

String _oldDate(Object? v) => v == null || v == '' ? '—' : '$v'.split('T').first;

String _oldCurrency(Object? v, String? currency) {
  if (v == null) return '—';
  final n = v is num ? v : num.tryParse('$v');
  if (n == null) return '$v';
  final d = minorDigits(currency);
  final s = n.toStringAsFixed(d);
  final neg = s.startsWith('-');
  final body = neg ? s.substring(1) : s;
  final parts = body.split('.');
  final buf = StringBuffer();
  for (var i = 0; i < parts[0].length; i++) {
    if (i > 0 && (parts[0].length - i) % 3 == 0) buf.write(',');
    buf.write(parts[0][i]);
  }
  final frac = parts.length > 1 ? '.${parts[1]}' : '';
  return '${neg ? '-' : ''}$buf$frac ${currency ?? ''}'.trim();
}

const _numbers = <Object?>[
  null, '', 'abc', 0, 0.0, -0.0, 1, -1, 7, 12, 999, 1000, -1000, 9999, 10000, 123456, 999999, 1000000, 1234567, -1234567, 17163568,
  1234567890123, 0.4, 0.5, 1.5, 2.5, 999.5, -999.5, 12.3456, -12.3456, 0.001, 1e9, '1234567', '-42', '12.5', ' 7', '1,234',
];

void main() {
  tearDown(() => _use('ko'));

  group('코드 라벨(labels.dart → ARB)', () {
    final tables = _labelTables();
    final ko = _arb('ko');

    test('LabelMap 표 56개 · 코드 320개, 번역하지 않는 표는 역할 · 색 · 단위 3개뿐', () {
      expect(tables.length, 56);
      expect(tables.values.fold<int>(0, (a, l) => a + l.length), 320);
      final src = File('lib/api/labels.dart').readAsStringSync();
      final plain = RegExp(r'const (\w+) = <String, String>\{').allMatches(src).map((m) => m[1]).toSet();
      expect(plain, {'aipRequiredApprover', 'ptlSeverityTone', 'fldMeasureUnits'}, reason: '새 코드 표는 LabelMap 으로(docs/I18N.md)');
    });

    test('모든 코드가 번역 표(code_labels_table.dart)에 있고, ARB ko 값 = labels.dart 원본', () {
      final koT = _t('ko'), enT = _t('en'), viT = _t('vi');
      final lblKeys = ko.keys.where((k) => k.startsWith('lbl')).toSet();
      expect(lblKeys.length, 320, reason: 'ARB lbl… 키 수 = 코드 수');
      for (final MapEntry(key: table, value: codes) in tables.entries) {
        for (final (code, koText) in codes) {
          expect(codeLabelOf(koT, table, code), koText, reason: '$table.$code ko');
          for (final (lang, t) in [('en', enT), ('vi', viT)]) {
            final v = codeLabelOf(t, table, code);
            expect(v, isNotNull, reason: '$lang $table.$code');
            expect(v!.trim(), isNotEmpty, reason: '$lang $table.$code');
            expect(RegExp('[가-힣]').hasMatch(v), isFalse, reason: '$lang $table.$code 에 한글이 남음: $v');
          }
        }
      }
      expect(codeLabelOf(enT, 'ptlKindLabel', 'NO_SUCH'), isNull);
    });

    test('코드 안 기술 용어 · 측정 항목 이름은 번역하지 않는다', () {
      for (final lang in ['en', 'vi']) {
        final t = _t(lang);
        for (final MapEntry(key: table, value: codes) in tables.entries) {
          for (final (code, koText) in codes) {
            for (final term in ['QAR', 'QA ', 'HRQ', 'CST', 'AI', 'DEAD', 'MISMATCH', 'VE', 'width_mm', 'length_m', 'area_m2', 'deflection_mm', 'tilt_permil']) {
              if (koText.contains(term)) expect(codeLabelOf(t, table, code), contains(term.trim()), reason: '$lang $table.$code');
            }
          }
        }
      }
    });

    test('ko 화면: 예전과 같은 값 · 모르는 코드는 코드 그대로 · null 은 —', () {
      _use('ko');
      expect(lbl(coreProjectStatusLabel, 'IN_PROGRESS'), '진행');
      expect(lbl(ptlKindLabel, 'QUOTE'), '견적 요청');
      expect(lbl(ptlKindLabel, 'NEW_CODE'), 'NEW_CODE');
      expect(lbl(ptlKindLabel, null), '—');
      expect(aipJobStatus['DEAD'], '중단(DEAD)');
    });

    test('en · vi 화면: 같은 호출이 언어를 따른다(lbl · [] · entries · 펼치기 · keys 순서)', () {
      _use('en');
      expect(lbl(ptlKindLabel, 'QUOTE'), 'Quote request');
      expect(facInspectionTypeLabel['REGULAR'], 'Regular safety inspection');
      expect(lbl(ptlKindLabel, 'NEW_CODE'), 'NEW_CODE');
      expect({'': '—', ...ptlReasonLabel}['LEAK'], 'Water leak');
      expect([for (final e in hrqCredStatusLabel.entries) e.value].first, 'Pending approval');
      _use('vi');
      expect(lbl(ptlKindLabel, 'EMERGENCY'), 'Kiểm tra khẩn cấp');
      expect(rptRevSteps['PUBLISHED'], 'Đã phát hành');
      expect(fldDefectTypes['CRK'], 'Vết nứt (width_mm · length_m)');
      expect(ptlKindLabel.keys.toList(), ['QUOTE', 'EMERGENCY', 'REINSPECTION', 'VERIFY_REPAIR']);
      expect(ptlKindLabel.length, 4);
      expect(ptlKindLabel.containsKey('QUOTE'), isTrue);
      expect(ptlKindLabel.containsKey('NOPE'), isFalse);
    });

    test('LabelMap 은 읽기 전용', () {
      expect(() => (ptlKindLabel as Map<String, String>)['X'] = 'y', throwsUnsupportedError);
      expect(() => (ptlKindLabel as Map<String, String>).remove('QUOTE'), throwsUnsupportedError);
      expect(() => (ptlKindLabel as Map<String, String>).clear(), throwsUnsupportedError);
    });
  });

  group('전역 언어 값(AppLocale)', () {
    test('LocaleState 가 정한 언어를 따라간다(저장된 선택 · 메뉴 선택)', () async {
      final st = MemoryStore()..data[LocaleState.key] = 'vi';
      final ls = LocaleState(st);
      await ls.load();
      expect(AppLocale.languageCode, 'vi');
      expect(fmtMoney(1234567), '1.234.567');
      await ls.select(const Locale('en'));
      expect(AppLocale.languageCode, 'en');
      expect(fmtKrw(1234567), 'KRW 1,234,567');
      await LocaleState(MemoryStore()).load();
      expect(AppLocale.languageCode, 'ko', reason: '저장 없음 · 기기 언어 없음 → ko');
    });

    test('지원하지 않는 언어는 ko', () {
      AppLocale.set(const Locale('ru'), rebuild: false);
      expect(AppLocale.languageCode, 'ko');
    });

    testWidgets('언어가 바뀌면 Localizations 에 기대지 않는 const 위젯도 다시 그린다', (t) async {
      await t.pumpWidget(const Directionality(textDirection: TextDirection.ltr, child: _Probe()));
      expect(find.text('견적 요청 · 1,234,567원 · 2026-12-03'), findsOneWidget);
      AppLocale.set(const Locale('en'));
      await t.pump();
      expect(find.text('Quote request · KRW 1,234,567 · Dec 3, 2026'), findsOneWidget);
      AppLocale.set(const Locale('vi'));
      await t.pump();
      expect(find.text('Yêu cầu báo giá · 1.234.567 KRW · 03/12/2026'), findsOneWidget);
    });
  });

  group('숫자 · 날짜 형식', () {
    test('ko 결과 = 묶음 R 전 함수(문자 단위로 같음)', () {
      _use('ko');
      for (final v in _numbers) {
        expect(fmtMoney(v), _oldMoney(v), reason: 'fmtMoney($v)');
        expect(fmtNum(v), _oldNum(v), reason: 'fmtNum($v)');
        expect(fmtNum(v, 3), _oldNum(v, 3), reason: 'fmtNum($v, 3)');
        for (final c in ['KRW', 'USD', 'VND', 'JPY', 'KGS', 'EUR', 'XXX', null]) {
          expect(fmtCurrency(v, c), _oldCurrency(v, c), reason: 'fmtCurrency($v, $c)');
        }
      }
      for (final v in [null, '', 'x', '2026-12-03', '2026-12-03T14:05:00', '2026-12-03T14:05:00Z', '2026-01-01T00:00:00+09:00', '2026-12', '2026-02-30']) {
        expect(fmtDateTime(v), _oldDateTime(v), reason: 'fmtDateTime($v)');
        expect(fmtDate(v), _oldDate(v), reason: 'fmtDate($v)');
      }
    });

    test('fmtMoney: 언어별 천 단위 구분자 · 0 · 음수 · 반올림 · 빈 값', () {
      final cases = <Object?, List<String>>{
        // 값: [ko, en, vi]
        0: ['0', '0', '0'],
        999: ['999', '999', '999'],
        1000: ['1,000', '1,000', '1.000'],
        1234567: ['1,234,567', '1,234,567', '1.234.567'],
        -1234567: ['-1,234,567', '-1,234,567', '-1.234.567'],
        1234567.5: ['1,234,568', '1,234,568', '1.234.568'],
        '17163568': ['17,163,568', '17,163,568', '17.163.568'],
        null: ['—', '—', '—'],
        '': ['—', '—', '—'],
        'n/a': ['n/a', 'n/a', 'n/a'],
      };
      for (final (i, lang) in ['ko', 'en', 'vi'].indexed) {
        _use(lang);
        for (final MapEntry(:key, :value) in cases.entries) {
          expect(fmtMoney(key), value[i], reason: '$lang fmtMoney($key)');
        }
      }
    });

    test('fmtKrw: ko 1,234,567원 · en KRW 1,234,567 · vi 1.234.567 KRW (음수 · 0 · 빈 값)', () {
      final cases = <Object?, List<String>>{
        1234567: ['1,234,567원', 'KRW 1,234,567', '1.234.567 KRW'],
        -1234567: ['-1,234,567원', '-KRW 1,234,567', '-1.234.567 KRW'],
        0: ['0원', 'KRW 0', '0 KRW'],
        999: ['999원', 'KRW 999', '999 KRW'],
        null: ['—', '—', '—'],
        'abc': ['abc', 'abc', 'abc'],
      };
      for (final (i, lang) in ['ko', 'en', 'vi'].indexed) {
        _use(lang);
        for (final MapEntry(:key, :value) in cases.entries) {
          expect(fmtKrw(key), value[i], reason: '$lang fmtKrw($key)');
        }
      }
    });

    test('fmtNum: 정수는 천 단위, 소수는 자릿수 고정 · 소수점 기호만 언어별', () {
      _use('en');
      expect(fmtNum(1234), '1,234');
      expect(fmtNum(12.3456), '12.35');
      expect(fmtNum(-0.125, 1), '-0.1');
      _use('vi');
      expect(fmtNum(1234), '1.234');
      expect(fmtNum(12.3456), '12,35');
      expect(fmtNum(12.3456, 3), '12,346');
      expect(fmtNum(null), '—');
    });

    test('fmtCurrency(다통화 /cst/fx-rates): 통화별 자릿수(ISO 4217) + 언어별 구분자 · 통화 표시', () {
      _use('ko');
      expect(fmtCurrency(17163568, 'KRW'), '17,163,568 KRW');
      expect(fmtCurrency('12345.6', 'USD'), '12,345.60 USD');
      expect(fmtCurrency(-250000.5, 'KGS'), '-250,000.50 KGS');
      _use('en');
      expect(fmtCurrency(17163568, 'KRW'), 'KRW 17,163,568');
      expect(fmtCurrency('12345.6', 'USD'), 'USD 12,345.60');
      expect(fmtCurrency(1000000, 'VND'), 'VND 1,000,000');
      expect(fmtCurrency(-250000.5, 'KGS'), '-KGS 250,000.50');
      expect(fmtCurrency(0, 'EUR'), 'EUR 0.00');
      expect(fmtCurrency(1234.4, 'JPY'), 'JPY 1,234');
      expect(fmtCurrency(12.5, null), '12.50');
      expect(fmtCurrency(null, 'USD'), '—');
      _use('vi');
      expect(fmtCurrency(17163568, 'KRW'), '17.163.568 KRW');
      expect(fmtCurrency('12345.6', 'USD'), '12.345,60 USD');
      expect(fmtCurrency(1000000, 'VND'), '1.000.000 ₫');
      expect(fmtCurrency(-250000.5, 'KGS'), '-250.000,50 KGS');
      expect(fmtCurrency(0, 'USD'), '0,00 USD');
      expect(fmtCurrency('x', 'USD'), 'x');
    });

    test('fmtDate · fmtDateTime: ko 2026-12-03 · en Dec 3, 2026 · vi 03/12/2026 (경계 · 잘못된 값)', () {
      _use('en');
      expect(fmtDate('2026-12-03'), 'Dec 3, 2026');
      expect(fmtDate('2026-12-03T23:59:59Z'), 'Dec 3, 2026', reason: '날짜 부분만, 시간대 변환 없음');
      expect(fmtDate('2026-01-01'), 'Jan 1, 2026');
      expect(fmtDate('2024-02-29'), 'Feb 29, 2024');
      expect(fmtDate('2026-02-30'), '2026-02-30', reason: '없는 날짜는 그대로');
      expect(fmtDate('2026-12'), '2026-12');
      expect(fmtDate(null), '—');
      expect(fmtDateTime('2026-12-03T14:05:00'), 'Dec 3, 2026 14:05');
      expect(fmtDateTime('2026-01-01T00:00:00'), 'Jan 1, 2026 00:00');
      expect(fmtDateTime('2026-12-31T23:59:00'), 'Dec 31, 2026 23:59');
      expect(fmtDateTime('not a date'), 'not a date');
      expect(fmtDateTime(''), '—');
      _use('vi');
      expect(fmtDate('2026-12-03'), '03/12/2026');
      expect(fmtDate('2026-01-09T10:00:00'), '09/01/2026');
      expect(fmtDateTime('2026-12-03T14:05:00'), '03/12/2026 14:05');
      expect(fmtDateTime('2026-01-01T00:00:00'), '01/01/2026 00:00');
      _use('ko');
      expect(fmtDate('2026-12-03T23:59:59Z'), '2026-12-03');
      expect(fmtDateTime('2026-12-03T14:05:00'), '2026-12-03 14:05');
    });

    test('형식 본체는 언어를 직접 받을 수도 있다(화면 언어와 무관한 시험 · 내보내기용)', () {
      _use('ko');
      expect(formatAmount(1234567, lang: 'vi'), '1.234.567');
      expect(formatKrw(-5, lang: 'en'), '-KRW 5');
      expect(formatDate('2026-12-03', lang: 'en'), 'Dec 3, 2026');
      expect(formatCurrency(1.5, 'USD', lang: 'vi'), '1,50 USD');
      expect(currencyMinorDigits('JPY'), 0);
      expect(currencyMinorDigits('ZZZ'), 2);
    });
  });
}

/// Localizations 에 의존하지 않는 const 위젯 — 언어가 바뀌어도 저절로 다시 그려지지 않는 경우를 흉내
class _Probe extends StatelessWidget {
  const _Probe();
  @override
  Widget build(BuildContext context) => Text('${lbl(ptlKindLabel, 'QUOTE')} · ${fmtKrw(1234567)} · ${fmtDate('2026-12-03')}');
}
