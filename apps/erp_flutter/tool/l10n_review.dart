// 번역 검수 도구 — ARB 3개(ko 원본 · en · vi)에서 검수할 키를 CSV 로 내보내고, 검수자가 고친 CSV 를 다시 ARB 에 넣는다.
// 묶음 AI(2026-12-04). 사용 방법 · 규칙: docs/I18N.md "번역 검수 도구".
//
// 쓰는 법(apps/erp_flutter 에서):
//   dart run tool/l10n_review.dart export [--out build/l10n_review.csv] [--split --out-dir build/l10n_review] [--lang en,vi] [--prefix cst,fcd]
//   dart run tool/l10n_review.dart import <a.csv> [b.csv …] [--date 2026-12-04] [--lang en,vi] [--rejects build/l10n_rejects.csv] [--dry-run]
//   dart run tool/l10n_review.dart status [--lang en,vi]
//   공통: --arb-dir lib/l10n (기본)
//
// CSV 칸(이 순서): key · module · ko · en · vi · description · status · reviewer · memo
//   - UTF-8 BOM · CRLF · RFC 4180 따옴표. 칸이 = + - @ 탭 · CR 로 시작하면 앞에 ' 를 붙인다(formula injection 방지). 읽을 때 그 ' 를 뗀다.
//   - status: 내보낼 때 NEEDS_REVIEW. 검수자가 REVIEWED 로 바꾼 줄만 넣는다(그 밖의 줄은 건너뜀).
//   - reviewer: REVIEWED 줄에 반드시 적는다(이름 또는 ID).
// import 거부 사유(거부 목록 CSV 의 reason 칸): KEY_MISSING · EMPTY_VALUE · HANGUL_IN_VALUE · PLACEHOLDER_MISMATCH · REVIEWER_MISSING · BAD_STATUS · DUPLICATE_KEY
// 넣은 키의 메타: "@key": {"x-review": "REVIEWED", "x-reviewer": "…", "x-reviewed-at": "yyyy-MM-dd"}
// ARB 를 바꾼 뒤에는 `flutter gen-l10n`(또는 flutter pub get · test)으로 lib/l10n/app_localizations*.dart 를 다시 만든다.
import 'dart:convert';
import 'dart:io';

const csvHeader = ['key', 'module', 'ko', 'en', 'vi', 'description', 'status', 'reviewer', 'memo'];
const needsReview = 'NEEDS_REVIEW';
const reviewed = 'REVIEWED';
const reviewLangs = ['en', 'vi'];

final _hangul = RegExp('[가-힣ㄱ-ㅎㅏ-ㅣ]');
final _placeholder = RegExp(r'\{(\w+)\s*[,}]');

typedef Arb = Map<String, dynamic>;

/// 키의 접두사(모듈) — 앞의 소문자 묶음. 예: cstFxaTitle → cst, lblRole → lbl
String modulePrefix(String key) => RegExp(r'^[a-z]+').firstMatch(key)?.group(0) ?? key;

/// 문자열의 placeholder 이름 집합({name} · {name, plural, …})
Set<String> placeholdersOf(String s) => _placeholder.allMatches(s).map((m) => m.group(1)!).toSet();

bool hasHangul(String s) => _hangul.hasMatch(s);

Iterable<String> messageKeys(Arb arb) => arb.keys.where((k) => !k.startsWith('@'));

String reviewStatusOf(Arb arb, String key) {
  final meta = arb['@$key'];
  return meta is Map ? '${meta['x-review'] ?? needsReview}' : needsReview;
}

// ------------------------------------------------------------------ CSV

/// formula injection 방지: = + - @ 탭 CR 로 시작하면 ' 를 앞에 붙인다
String csvSafe(String v) => v.isNotEmpty && '=+-@\t\r'.contains(v[0]) ? "'$v" : v;

/// [csvSafe] 되돌리기: ' 뒤가 = + - @ 탭 CR 이면 ' 를 뗀다
String csvUnsafe(String v) => v.length >= 2 && v[0] == "'" && '=+-@\t\r'.contains(v[1]) ? v.substring(1) : v;

String _quote(String v) => RegExp('[",\r\n]').hasMatch(v) ? '"${v.replaceAll('"', '""')}"' : v;

/// 행 목록 → CSV 문자열(CRLF, 끝 줄바꿈 포함, BOM 없음 — [csvFileBytes] 가 붙인다)
String toCsv(List<List<String>> rows) => rows.map((r) => r.map((c) => _quote(csvSafe(c))).join(',')).map((l) => '$l\r\n').join();

List<int> csvFileBytes(String csv) => [0xEF, 0xBB, 0xBF, ...utf8.encode(csv)];

/// RFC 4180 CSV 읽기(BOM 제거 · CRLF/LF · 따옴표 안 줄바꿈). 칸 값은 [csvUnsafe] 를 거친다.
List<List<String>> parseCsv(String text) {
  final s = text.startsWith('﻿') ? text.substring(1) : text;
  final rows = <List<String>>[];
  var row = <String>[];
  final cell = StringBuffer();
  var inQuotes = false;
  var any = false; // 이 줄에 읽은 글자가 있나
  for (var i = 0; i < s.length; i++) {
    final c = s[i];
    if (inQuotes) {
      if (c == '"') {
        if (i + 1 < s.length && s[i + 1] == '"') {
          cell.write('"');
          i++;
        } else {
          inQuotes = false;
        }
      } else {
        cell.write(c);
      }
      continue;
    }
    if (c == '"') {
      inQuotes = true;
      any = true;
    } else if (c == ',') {
      row.add(cell.toString());
      cell.clear();
      any = true;
    } else if (c == '\r' || c == '\n') {
      if (c == '\r' && i + 1 < s.length && s[i + 1] == '\n') i++;
      if (any || cell.isNotEmpty) {
        row.add(cell.toString());
        rows.add(row);
      }
      row = <String>[];
      cell.clear();
      any = false;
    } else {
      cell.write(c);
      any = true;
    }
  }
  if (any || cell.isNotEmpty) {
    row.add(cell.toString());
    rows.add(row);
  }
  return [for (final r in rows) r.map(csvUnsafe).toList()];
}

// ------------------------------------------------------------------ ARB 읽기 · 쓰기

class ArbSet {
  ArbSet(this.ko, this.en, this.vi);
  final Arb ko, en, vi;
  Arb of(String lang) => switch (lang) { 'ko' => ko, 'en' => en, 'vi' => vi, _ => throw ArgumentError('lang $lang') };

  static Arb _read(String dir, String lang) => (jsonDecode(File('$dir/app_$lang.arb').readAsStringSync()) as Map).cast<String, dynamic>();

  static ArbSet load(String dir) => ArbSet(_read(dir, 'ko'), _read(dir, 'en'), _read(dir, 'vi'));

  /// 키 순서 · 들여쓰기 2칸 · 끝 줄바꿈을 지킨다(기존 파일과 같은 모양).
  static String encode(Arb arb) => '${const JsonEncoder.withIndent('  ').convert(arb)}\n';

  void save(String dir, Iterable<String> langs) {
    for (final l in langs) {
      File('$dir/app_$l.arb').writeAsStringSync(encode(of(l)));
    }
  }
}

// ------------------------------------------------------------------ export

/// 검수할 줄: 고른 언어([langs]) 중 하나라도 NEEDS_REVIEW 인 키. [prefixes] 가 있으면 그 모듈만. ko 키 순서.
List<List<String>> exportRows(ArbSet a, {List<String> langs = reviewLangs, Set<String>? prefixes}) {
  final out = <List<String>>[];
  for (final k in messageKeys(a.ko)) {
    final m = modulePrefix(k);
    if (prefixes != null && !prefixes.contains(m)) continue;
    if (!langs.any((l) => reviewStatusOf(a.of(l), k) == needsReview)) continue;
    final desc = a.ko['@$k'] is Map ? '${(a.ko['@$k'] as Map)['description'] ?? ''}' : '';
    out.add([k, m, '${a.ko[k] ?? ''}', '${a.en[k] ?? ''}', '${a.vi[k] ?? ''}', desc, needsReview, '', '']);
  }
  return out;
}

/// 모듈별로 나눈 CSV 문자열(모듈 → CSV, 머리줄 포함)
Map<String, String> exportByModule(List<List<String>> rows) {
  final by = <String, List<List<String>>>{};
  for (final r in rows) {
    (by[r[1]] ??= []).add(r);
  }
  return {for (final e in by.entries) e.key: toCsv([csvHeader, ...e.value])};
}

// ------------------------------------------------------------------ import

class Reject {
  Reject(this.file, this.line, this.key, this.reason, this.detail);
  final String file, key, reason, detail;
  final int line;
  List<String> toRow() => [file, '$line', key, reason, detail];
  @override
  String toString() => '$file:$line $key $reason $detail';
}

class ImportResult {
  final applied = <String>[]; // 넣은 키
  final skipped = <String>[]; // status 가 REVIEWED 가 아닌 줄
  final rejects = <Reject>[];
}

/// CSV 줄을 검사하고 통과한 줄만 [a] 에 넣는다(메모리). 파일 쓰기는 호출자가 한다.
/// - 같은 키를 이미 넣었으면 뒤의 줄을 DUPLICATE_KEY 로 거부한다.
/// - 한 줄에 거부 사유가 하나라도 있으면 그 줄은 전부 넣지 않는다(en 만 맞아도 넣지 않음).
ImportResult applyCsv(ArbSet a, List<(String, List<List<String>>)> files, {required String date, List<String> langs = reviewLangs}) {
  final res = ImportResult();
  final seen = <String>{};
  for (final (name, rows) in files) {
    if (rows.isEmpty) continue;
    final head = rows.first.map((h) => h.trim()).toList();
    final col = {for (final h in csvHeader) h: head.indexOf(h)};
    for (final h in ['key', 'en', 'vi', 'status', 'reviewer']) {
      if (col[h]! < 0) {
        res.rejects.add(Reject(name, 1, '', 'BAD_HEADER', h));
        return res;
      }
    }
    String cell(List<String> r, String h) => col[h]! < r.length && col[h]! >= 0 ? r[col[h]!] : '';
    for (var i = 1; i < rows.length; i++) {
      final r = rows[i];
      final line = i + 1;
      final key = cell(r, 'key').trim();
      if (key.isEmpty && r.every((c) => c.trim().isEmpty)) continue;
      final status = cell(r, 'status').trim().toUpperCase();
      if (status != reviewed) {
        if (status == needsReview || status.isEmpty) {
          res.skipped.add(key);
        } else {
          res.rejects.add(Reject(name, line, key, 'BAD_STATUS', status));
        }
        continue;
      }
      final problems = <(String, String)>[];
      if (!a.ko.containsKey(key) || key.startsWith('@')) problems.add(('KEY_MISSING', key));
      if (seen.contains(key)) problems.add(('DUPLICATE_KEY', key));
      final reviewer = cell(r, 'reviewer').trim();
      if (reviewer.isEmpty) problems.add(('REVIEWER_MISSING', ''));
      if (a.ko.containsKey(key)) {
        final ph = placeholdersOf('${a.ko[key]}');
        for (final l in langs) {
          final v = cell(r, l);
          if (v.trim().isEmpty) {
            problems.add(('EMPTY_VALUE', l));
            continue;
          }
          if (hasHangul(v)) problems.add(('HANGUL_IN_VALUE', '$l: $v'));
          final got = placeholdersOf(v);
          if (got.length != ph.length || !got.containsAll(ph)) {
            problems.add(('PLACEHOLDER_MISMATCH', '$l: ko {${(ph.toList()..sort()).join(',')}} / $l {${(got.toList()..sort()).join(',')}}'));
          }
        }
      }
      if (problems.isNotEmpty) {
        for (final (reason, detail) in problems) {
          res.rejects.add(Reject(name, line, key, reason, detail));
        }
        continue;
      }
      for (final l in langs) {
        final arb = a.of(l);
        arb[key] = cell(r, l);
        final meta = arb['@$key'] is Map ? Map<String, dynamic>.from(arb['@$key'] as Map) : <String, dynamic>{};
        meta['x-review'] = reviewed;
        meta['x-reviewer'] = reviewer;
        meta['x-reviewed-at'] = date;
        arb['@$key'] = meta;
      }
      seen.add(key);
      res.applied.add(key);
    }
  }
  return res;
}

// ------------------------------------------------------------------ status

/// 접두사별 (en REVIEWED, en NEEDS_REVIEW, vi REVIEWED, vi NEEDS_REVIEW). 키 수가 많은 순.
Map<String, Map<String, (int, int)>> statusByPrefix(ArbSet a, {List<String> langs = reviewLangs}) {
  final out = <String, Map<String, (int, int)>>{};
  for (final k in messageKeys(a.ko)) {
    final m = out[modulePrefix(k)] ??= {for (final l in langs) l: (0, 0)};
    for (final l in langs) {
      final (rv, nr) = m[l]!;
      m[l] = reviewStatusOf(a.of(l), k) == reviewed ? (rv + 1, nr) : (rv, nr + 1);
    }
  }
  return out;
}

String statusMarkdown(Map<String, Map<String, (int, int)>> s, {List<String> langs = reviewLangs}) {
  final b = StringBuffer('| 접두사 | 키 | ${[for (final l in langs) '$l REVIEWED | $l NEEDS_REVIEW'].join(' | ')} |\n');
  b.write('|---|---:|${List.filled(langs.length * 2, '---:').join('|')}|\n');
  final rows = s.entries.toList()..sort((x, y) => _total(y.value).compareTo(_total(x.value)) != 0 ? _total(y.value).compareTo(_total(x.value)) : x.key.compareTo(y.key));
  final sum = {for (final l in langs) l: (0, 0)};
  for (final e in rows) {
    b.write('| ${e.key} | ${_total(e.value)} | ${[for (final l in langs) '${e.value[l]!.$1} | ${e.value[l]!.$2}'].join(' | ')} |\n');
    for (final l in langs) {
      sum[l] = (sum[l]!.$1 + e.value[l]!.$1, sum[l]!.$2 + e.value[l]!.$2);
    }
  }
  b.write('| 합계 | ${_total(sum)} | ${[for (final l in langs) '${sum[l]!.$1} | ${sum[l]!.$2}'].join(' | ')} |\n');
  return b.toString();
}

int _total(Map<String, (int, int)> m) => m.isEmpty ? 0 : m.values.first.$1 + m.values.first.$2;

// ------------------------------------------------------------------ 명령줄

String _today() {
  final n = DateTime.now();
  return '${n.year}-${n.month.toString().padLeft(2, '0')}-${n.day.toString().padLeft(2, '0')}';
}

/// --name value 꼴 옵션과 그 밖의 인자
(Map<String, String>, List<String>) _opts(List<String> args) {
  final o = <String, String>{};
  final rest = <String>[];
  for (var i = 0; i < args.length; i++) {
    final a = args[i];
    if (a == '--split' || a == '--dry-run') {
      o[a.substring(2)] = 'true';
    } else if (a.startsWith('--')) {
      if (i + 1 >= args.length) throw ArgumentError('$a 값이 없음');
      o[a.substring(2)] = args[++i];
    } else {
      rest.add(a);
    }
  }
  return (o, rest);
}

List<String> _langs(Map<String, String> o) {
  final l = (o['lang'] ?? reviewLangs.join(',')).split(',').map((x) => x.trim()).where((x) => x.isNotEmpty).toList();
  for (final x in l) {
    if (!reviewLangs.contains(x)) throw ArgumentError('--lang 은 en · vi 만: $x');
  }
  return l;
}

/// 명령 실행. 돌려주는 값 = 종료 코드(0 성공, 1 거부 있음, 64 사용법 오류).
int run(List<String> args, {StringSink? out}) {
  final o0 = out ?? stdout;
  if (args.isEmpty) {
    o0.writeln('사용법: dart run tool/l10n_review.dart export|import|status [옵션] — 파일 머리 주석 참고');
    return 64;
  }
  final (o, rest) = _opts(args.sublist(1));
  final dir = o['arb-dir'] ?? 'lib/l10n';
  final langs = _langs(o);
  final a = ArbSet.load(dir);
  switch (args.first) {
    case 'export':
      final prefixes = o['prefix']?.split(',').map((x) => x.trim()).where((x) => x.isNotEmpty).toSet();
      final rows = exportRows(a, langs: langs, prefixes: prefixes);
      if (o['split'] == 'true') {
        final d = Directory(o['out-dir'] ?? 'build/l10n_review')..createSync(recursive: true);
        final parts = exportByModule(rows);
        for (final e in parts.entries) {
          File('${d.path}/l10n_review_${e.key}.csv').writeAsBytesSync(csvFileBytes(e.value));
        }
        o0.writeln('export: ${rows.length}줄 · 파일 ${parts.length}개 → ${d.path}/l10n_review_<모듈>.csv');
      } else {
        final f = File(o['out'] ?? 'build/l10n_review.csv')..parent.createSync(recursive: true);
        f.writeAsBytesSync(csvFileBytes(toCsv([csvHeader, ...rows])));
        o0.writeln('export: ${rows.length}줄 → ${f.path}');
      }
      return 0;
    case 'import':
      if (rest.isEmpty) {
        o0.writeln('import: CSV 파일을 하나 이상 주세요');
        return 64;
      }
      final files = [for (final p in rest) (p, parseCsv(utf8.decode(File(p).readAsBytesSync())))];
      final res = applyCsv(a, files, date: o['date'] ?? _today(), langs: langs);
      if (o['dry-run'] != 'true' && res.applied.isNotEmpty) a.save(dir, langs);
      if (res.rejects.isNotEmpty) {
        final rf = File(o['rejects'] ?? 'build/l10n_rejects.csv')..parent.createSync(recursive: true);
        rf.writeAsBytesSync(csvFileBytes(toCsv([
          ['file', 'line', 'key', 'reason', 'detail'],
          for (final r in res.rejects) r.toRow(),
        ])));
        for (final r in res.rejects) {
          o0.writeln('거부 $r');
        }
        o0.writeln('거부 목록 → ${rf.path}');
      }
      o0.writeln('import: 넣음 ${res.applied.length} · 건너뜀(REVIEWED 아님) ${res.skipped.length} · 거부 ${res.rejects.length}${o['dry-run'] == 'true' ? ' (dry-run, 파일 안 바꿈)' : ''}');
      if (res.applied.isNotEmpty && o['dry-run'] != 'true') o0.writeln('다음: flutter gen-l10n 으로 lib/l10n/app_localizations*.dart 를 다시 만든다');
      return res.rejects.isEmpty ? 0 : 1;
    case 'status':
      o0.write(statusMarkdown(statusByPrefix(a, langs: langs), langs: langs));
      return 0;
    default:
      o0.writeln('알 수 없는 명령: ${args.first} (export · import · status)');
      return 64;
  }
}

void main(List<String> args) {
  exitCode = run(args);
}
