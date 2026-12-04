// ignore: implementation_imports — material_ui 의 GlobalMaterialLocalizations 와 같은 방법으로 intl 날짜 자료(ko · en · vi …)를 올린다
import 'package:flutter_localizations/src/utils/date_localizations.dart' as date_data;
import 'package:intl/intl.dart' as intl;
import 'package:intl/number_symbols.dart' show NumberSymbols;

import 'app_locale.dart';

/// 숫자 · 날짜 형식(언어별) — 2026-12-03 묶음 R. docs/I18N.md "숫자 · 날짜 형식".
///
/// 화면 함수 `fmtMoney` · `fmtNum` · `fmtDateTime` · `fmtDate`(lib/widgets/common.dart) · `fmtCurrency`(lib/api/i18n_fx_api.dart)가
/// 호출 모양을 그대로 두고 여기를 부른다. [lang] 을 주지 않으면 현재 화면 언어([AppLocale]).
///
/// | 언어 | 금액(통화 없음) | 원화 금액 | 날짜 | 날짜 · 시각 | 소수 |
/// |---|---|---|---|---|---|
/// | ko | 1,234,567 | 1,234,567원 | 2026-12-03 | 2026-12-03 14:05 | 12.35 |
/// | en | 1,234,567 | KRW 1,234,567 | Dec 3, 2026 | Dec 3, 2026 14:05 | 12.35 |
/// | vi | 1.234.567 | 1.234.567 KRW | 03/12/2026 | 03/12/2026 14:05 | 12,35 |
///
/// ko 결과는 묶음 R 전과 문자 단위로 같다(기존 시험 기대값). 반올림은 Dart `round()` · `toStringAsFixed` 그대로이고,
/// 언어별로 바뀌는 것은 천 단위 · 소수 구분자(intl NumberSymbols)와 날짜 모양(intl DateFormat)뿐이다.

String _lang(String? lang) => lang ?? AppLocale.languageCode;

final _symbols = <String, NumberSymbols>{};

/// intl 의 언어별 숫자 기호(GROUP_SEP · DECIMAL_SEP). ko · en = ',' '.', vi = '.' ','.
NumberSymbols numberSymbols(String lang) =>
    _symbols.putIfAbsent(lang, () => intl.NumberFormat.decimalPattern(lang).symbols);

/// 숫자 문자열("-1234567.50")의 정수 부분에 천 단위 구분자, 소수점은 언어 기호로
String localizeDigits(String fixed, String lang) {
  final sym = numberSymbols(lang);
  final neg = fixed.startsWith('-');
  final body = neg ? fixed.substring(1) : fixed;
  final dot = body.indexOf('.');
  final ip = dot < 0 ? body : body.substring(0, dot);
  final b = StringBuffer();
  for (var i = 0; i < ip.length; i++) {
    if (i > 0 && (ip.length - i) % 3 == 0) b.write(sym.GROUP_SEP);
    b.write(ip[i]);
  }
  if (dot >= 0) b.write('${sym.DECIMAL_SEP}${body.substring(dot + 1)}');
  return '${neg ? '-' : ''}$b';
}

num? _num(Object? v) {
  final n = v is num ? v : num.tryParse('$v');
  if (n == null || (n is double && !n.isFinite)) return null;
  return n;
}

/// 정수로 반올림한 금액 · 수(통화 기호 없음). null · '' → '—', 숫자가 아니면 그대로.
String formatAmount(Object? v, {String? lang}) {
  if (v == null || v == '') return '—';
  final n = _num(v);
  if (n == null) return '$v';
  final neg = n < 0;
  final digits = n.abs().round().toString();
  return '${neg ? '-' : ''}${localizeDigits(digits, _lang(lang))}';
}

/// 원화 금액(통화 표시 포함): ko 1,234,567원 · en KRW 1,234,567 · vi 1.234.567 KRW (vi 는 통화 코드 KRW — [_viSymbol], 구분자만 vi)
String formatKrw(Object? v, {String? lang}) {
  final l = _lang(lang);
  final a = formatAmount(v, lang: l);
  if (a == '—' || _num(v) == null) return a;
  final neg = a.startsWith('-');
  final body = neg ? a.substring(1) : a;
  return switch (l) {
    'en' => '${neg ? '-' : ''}KRW $body',
    'vi' => '$a ${_viSymbol['KRW'] ?? 'KRW'}',
    _ => '$a원',
  };
}

/// 수: 정수 값이면 [formatAmount], 아니면 소수 [digits] 자리(천 단위 구분 없음 — 예전과 같음, 소수점만 언어 기호)
String formatDecimal(Object? v, {int digits = 2, String? lang}) {
  if (v == null || v == '') return '—';
  final n = _num(v);
  if (n == null) return '$v';
  final l = _lang(lang);
  if (n == n.roundToDouble()) return formatAmount(n, lang: l);
  final s = n.toStringAsFixed(digits);
  final dec = numberSymbols(l).DECIMAL_SEP;
  return dec == '.' ? s : s.replaceFirst('.', dec);
}

/// ISO 4217 소수 자릿수(서버 /cst/currencies 와 같은 값). 모르는 통화는 2.
int currencyMinorDigits(String? currency) =>
    const {'KRW': 0, 'VND': 0, 'JPY': 0, 'USD': 2, 'KGS': 2, 'EUR': 2}[currency] ?? 2;

/// vi 에서 통화 코드 대신 쓰는 기호(그 밖의 통화는 코드). 원화는 2026-12-04 묶음 W 부터 기호 ₩ 대신 코드 KRW(이 표 한 곳).
const _viSymbol = {'VND': '₫'};

/// 통화 금액: 통화별 자릿수(ISO 4217) + 언어별 구분자 + 통화 표시.
/// ko "1,234.50 USD"(예전 그대로) · en "USD 1,234.50" · vi "1.234,50 USD" · "1.000.000 ₫" · "17.163.568 KRW".
String formatCurrency(Object? v, String? currency, {String? lang}) {
  if (v == null) return '—';
  final n = _num(v);
  if (n == null) return '$v';
  final l = _lang(lang);
  final s = localizeDigits(n.toStringAsFixed(currencyMinorDigits(currency)), l);
  if (currency == null || currency.isEmpty) return s;
  final neg = s.startsWith('-');
  final body = neg ? s.substring(1) : s;
  return switch (l) {
    'en' => '${neg ? '-' : ''}$currency $body',
    'vi' => '$s ${_viSymbol[currency] ?? currency}',
    _ => '$s $currency',
  };
}

bool _dateDataLoaded = false;

intl.DateFormat _dateFormat(String lang) {
  if (!_dateDataLoaded) {
    date_data.loadDateIntlDataIfNotLoaded();
    _dateDataLoaded = true;
  }
  return switch (lang) {
    'en' => intl.DateFormat.yMMMd('en'),
    'vi' => intl.DateFormat('dd/MM/yyyy', 'vi'),
    _ => intl.DateFormat('yyyy-MM-dd', 'ko'),
  };
}

String _two(int x) => x.toString().padLeft(2, '0');

/// 날짜(시각 없음): ko 2026-12-03 · en Dec 3, 2026 · vi 03/12/2026.
/// ISO 문자열의 날짜 부분만 쓴다(시간대 변환 없음 — 예전 ko 와 같음). yyyy-MM-dd 가 아니면 날짜 부분 그대로.
String formatDate(Object? v, {String? lang}) {
  if (v == null || v == '') return '—';
  final d = '$v'.split('T').first;
  final l = _lang(lang);
  if (l == 'ko') return d;
  final m = RegExp(r'^(\d{4})-(\d{2})-(\d{2})$').firstMatch(d);
  if (m == null) return d;
  final date = DateTime(int.parse(m[1]!), int.parse(m[2]!), int.parse(m[3]!));
  if (date.month != int.parse(m[2]!) || date.day != int.parse(m[3]!)) return d; // 2026-02-30 같은 값
  return _dateFormat(l).format(date);
}

/// 날짜 · 시각(기기 시간대, 24시간): ko 2026-12-03 14:05 · en Dec 3, 2026 14:05 · vi 03/12/2026 14:05.
/// 읽지 못하는 값은 그대로.
String formatDateTime(Object? v, {String? lang}) {
  if (v == null || v == '') return '—';
  final d = DateTime.tryParse('$v');
  if (d == null) return '$v';
  final t = d.toLocal();
  final hm = '${_two(t.hour)}:${_two(t.minute)}';
  final l = _lang(lang);
  if (l == 'ko') return '${t.year}-${_two(t.month)}-${_two(t.day)} $hm';
  return '${_dateFormat(l).format(t)} $hm';
}
