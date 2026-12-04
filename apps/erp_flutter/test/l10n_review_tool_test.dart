import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

import '../tool/l10n_review.dart';

/// 묶음 AI(2026-12-04): 번역 검수 도구 tool/l10n_review.dart — 작은 ARB 견본(합성)으로 export → 검수 → import 왕복.
Map<String, Object> _ko() => {
      '@@locale': 'ko',
      'cstTitle': '원가',
      '@cstTitle': {'description': '원가 화면 제목'},
      'cstRows': '{count}행 · {sum}원',
      '@cstRows': {
        'description': '행 수와 합계',
        'placeholders': {'count': {'type': 'String'}, 'sum': {'type': 'String'}},
      },
      'fcdFormula': '=합계',
      '@fcdFormula': {'description': '수식처럼 보이는 값(합성)'},
      'fcdDone': '끝',
      '@fcdDone': {'description': '이미 검수한 키'},
    };

Map<String, Object> _tr(String lang, Map<String, String> v) => {
      '@@locale': lang,
      for (final e in v.entries) ...{
        e.key: e.value,
        '@${e.key}': {'x-review': e.key == 'fcdDone' ? 'REVIEWED' : 'NEEDS_REVIEW'},
      },
    };

Directory _sample() {
  final d = Directory.systemTemp.createTempSync('l10n_review_');
  void w(String lang, Map<String, Object> m) => File('${d.path}/app_$lang.arb').writeAsStringSync(ArbSet.encode(m));
  w('ko', _ko());
  w('en', _tr('en', {'cstTitle': 'Cost', 'cstRows': '{count} rows · KRW {sum}', 'fcdFormula': '=Total', 'fcdDone': 'Done'}));
  w('vi', _tr('vi', {'cstTitle': 'Chi phí', 'cstRows': '{count} dòng · {sum} KRW', 'fcdFormula': '=Tổng', 'fcdDone': 'Xong'}));
  return d;
}

void main() {
  late Directory dir;
  setUp(() => dir = _sample());
  tearDown(() => dir.deleteSync(recursive: true));

  group('CSV', () {
    test('따옴표 · 쉼표 · 줄바꿈 · formula injection 방지 왕복(BOM · CRLF)', () {
      final rows = [
        ['a,b', 'he said "hi"', 'line1\nline2'],
        ['=SUM(A1)', '+1', '-2'],
        ['@cmd', "'plain", ''],
      ];
      final csv = toCsv(rows);
      expect(csv, contains("'=SUM(A1)"));
      expect(csv.split('\r\n').first, '"a,b","he said ""hi""","line1\nline2"', reason: '칸 안 줄바꿈은 따옴표 안에 그대로');
      final bytes = csvFileBytes(csv);
      expect(bytes.sublist(0, 3), [0xEF, 0xBB, 0xBF]);
      expect(parseCsv(utf8.decode(bytes)), rows, reason: "읽을 때 붙인 ' 를 떼고, 원래 ' 로 시작한 값은 그대로");
    });

    test('LF 만 쓴 CSV 도 읽는다 · 빈 줄은 건너뛴다', () {
      expect(parseCsv('k,v\nx,1\n\ny,2'), [
        ['k', 'v'],
        ['x', '1'],
        ['y', '2'],
      ]);
    });
  });

  group('export', () {
    test('NEEDS_REVIEW 키만 · 칸 순서 · 접두사 · 설명', () {
      final a = ArbSet.load(dir.path);
      final rows = exportRows(a);
      expect(rows.map((r) => r[0]), ['cstTitle', 'cstRows', 'fcdFormula'], reason: 'fcdDone 은 en · vi 모두 REVIEWED');
      expect(rows[1], ['cstRows', 'cst', '{count}행 · {sum}원', '{count} rows · KRW {sum}', '{count} dòng · {sum} KRW', '행 수와 합계', 'NEEDS_REVIEW', '', '']);
      expect(exportRows(a, prefixes: {'fcd'}).map((r) => r[0]), ['fcdFormula']);
    });

    test('모듈별 파일 분할 · 명령줄(export --split)', () {
      final out = StringBuffer();
      final code = run(['export', '--arb-dir', dir.path, '--split', '--out-dir', '${dir.path}/out'], out: out);
      expect(code, 0);
      final files = Directory('${dir.path}/out').listSync().map((f) => f.uri.pathSegments.last).toList()..sort();
      expect(files, ['l10n_review_cst.csv', 'l10n_review_fcd.csv']);
      final fcd = File('${dir.path}/out/l10n_review_fcd.csv').readAsBytesSync();
      expect(fcd.sublist(0, 3), [0xEF, 0xBB, 0xBF]);
      expect(utf8.decode(fcd.sublist(3)), contains("'=합계"), reason: '수식처럼 시작하는 칸은 앞에 따옴표');
      expect(parseCsv(utf8.decode(fcd))[1][2], '=합계');
    });
  });

  group('import', () {
    List<List<String>> reviewedCsv(ArbSet a, {String reviewer = 'reviewer-1'}) {
      final rows = exportRows(a);
      for (final r in rows) {
        r[6] = 'REVIEWED';
        r[7] = reviewer;
      }
      rows[0][3] = 'Cost overview';
      return [csvHeader, ...rows];
    }

    test('왕복: export → 검수(REVIEWED · 검수자) → import → ARB en · vi 값 · x-review · 검수자 · 날짜', () {
      final a = ArbSet.load(dir.path);
      final csvPath = '${dir.path}/rev.csv';
      File(csvPath).writeAsBytesSync(csvFileBytes(toCsv(reviewedCsv(a))));
      final out = StringBuffer();
      expect(run(['import', csvPath, '--arb-dir', dir.path, '--date', '2026-12-04'], out: out), 0, reason: '$out');
      final en = (jsonDecode(File('${dir.path}/app_en.arb').readAsStringSync()) as Map).cast<String, dynamic>();
      final vi = (jsonDecode(File('${dir.path}/app_vi.arb').readAsStringSync()) as Map).cast<String, dynamic>();
      expect(en['cstTitle'], 'Cost overview');
      expect(en['fcdFormula'], '=Total', reason: "CSV 의 ' 를 떼고 넣는다");
      expect(en['@cstTitle'], {'x-review': 'REVIEWED', 'x-reviewer': 'reviewer-1', 'x-reviewed-at': '2026-12-04'});
      expect((vi['@cstRows'] as Map)['x-review'], 'REVIEWED');
      expect(en.keys.toList(), ['@@locale', 'cstTitle', '@cstTitle', 'cstRows', '@cstRows', 'fcdFormula', '@fcdFormula', 'fcdDone', '@fcdDone'], reason: '키 순서 유지');
      // ko 는 바꾸지 않는다
      expect(File('${dir.path}/app_ko.arb').readAsStringSync(), ArbSet.encode(_ko()));
      // 다시 export 하면 남은 줄 0
      expect(exportRows(ArbSet.load(dir.path)), isEmpty);
      expect(out.toString(), contains('넣음 3'));
    });

    test('거부: placeholder 불일치 · 빈 값 · 한글 섞임 · 키 없음 · 검수자 없음 · 이상한 상태 · 중복 — 거부된 줄은 넣지 않는다', () {
      final a = ArbSet.load(dir.path);
      final h = csvHeader;
      List<String> row(String k, String en, String vi, {String st = 'REVIEWED', String who = 'r1'}) => [k, modulePrefix(k), '', en, vi, '', st, who, ''];
      final res = applyCsv(a, [
        ('x.csv', [
          h,
          row('cstRows', '{count} rows', '{count} dòng · {sum} KRW'), // en 에 {sum} 빠짐
          row('cstTitle', 'Cost', ''), // vi 빈 값
          row('fcdFormula', '=Total', '=Tổng 합계'), // vi 한글
          row('noSuchKey', 'x', 'y'),
          row('fcdDone', 'Done', 'Xong', who: ''),
          row('cstTitle', 'Cost', 'Chi phí', st: 'OK?'),
          row('fcdDone', 'Done!', 'Xong!'),
          row('fcdDone', 'Done!!', 'Xong!!'),
          row('cstTitle', 'Cost', 'Chi phí', st: 'NEEDS_REVIEW'),
        ]),
      ], date: '2026-12-04');
      expect(res.rejects.map((r) => '${r.line} ${r.reason}'), [
        '2 PLACEHOLDER_MISMATCH',
        '3 EMPTY_VALUE',
        '4 HANGUL_IN_VALUE',
        '5 KEY_MISSING',
        '6 REVIEWER_MISSING',
        '7 BAD_STATUS',
        '9 DUPLICATE_KEY',
      ]);
      expect(res.applied, ['fcdDone']);
      expect(res.skipped, ['cstTitle']);
      expect(a.en['cstRows'], '{count} rows · KRW {sum}', reason: '거부된 줄은 그대로');
      expect(a.vi['cstTitle'], 'Chi phí');
      expect(a.en['fcdDone'], 'Done!');
    });

    test('명령줄: 거부가 있으면 종료 코드 1 · 거부 목록 CSV · --dry-run 은 파일을 안 바꾼다', () {
      final a = ArbSet.load(dir.path);
      final rows = reviewedCsv(a);
      rows[2][3] = '{count} rows'; // cstRows placeholder 불일치
      final csvPath = '${dir.path}/rev.csv';
      File(csvPath).writeAsBytesSync(csvFileBytes(toCsv(rows)));
      final before = File('${dir.path}/app_en.arb').readAsStringSync();
      final rej = '${dir.path}/rejects.csv';
      expect(run(['import', csvPath, '--arb-dir', dir.path, '--dry-run', '--rejects', rej], out: StringBuffer()), 1);
      expect(File('${dir.path}/app_en.arb').readAsStringSync(), before);
      final r = parseCsv(utf8.decode(File(rej).readAsBytesSync()));
      expect(r.first, ['file', 'line', 'key', 'reason', 'detail']);
      expect(r[1].sublist(1, 4), ['3', 'cstRows', 'PLACEHOLDER_MISMATCH']);
      expect(run(['import', csvPath, '--arb-dir', dir.path, '--lang', 'en', '--rejects', rej, '--date', '2026-12-05'], out: StringBuffer()), 1);
      final en = ArbSet.load(dir.path).en;
      expect((en['@cstTitle'] as Map)['x-reviewed-at'], '2026-12-05');
      expect(ArbSet.load(dir.path).vi['@cstTitle'], {'x-review': 'NEEDS_REVIEW'}, reason: '--lang en 이면 vi 는 그대로');
    });
  });

  group('status', () {
    test('접두사별 REVIEWED / NEEDS_REVIEW 수 · Markdown 표', () {
      final s = statusByPrefix(ArbSet.load(dir.path));
      expect(s['cst'], {'en': (0, 2), 'vi': (0, 2)});
      expect(s['fcd'], {'en': (1, 1), 'vi': (1, 1)});
      final md = StringBuffer();
      expect(run(['status', '--arb-dir', dir.path], out: md), 0);
      expect(md.toString(), contains('| cst | 2 | 0 | 2 | 0 | 2 |'));
      expect(md.toString(), contains('| 합계 | 4 | 1 | 3 | 1 | 3 |'));
    });

    test('실제 ARB: ko = en = vi 키 · 모든 키가 표에 들어간다', () {
      final a = ArbSet.load('lib/l10n');
      final s = statusByPrefix(a);
      final total = s.values.fold<int>(0, (n, m) => n + m['en']!.$1 + m['en']!.$2);
      expect(total, messageKeys(a.ko).length);
      expect(ArbSet.encode(a.en), File('lib/l10n/app_en.arb').readAsStringSync(), reason: '다시 써도 파일 모양이 같다(diff 0)');
    });
  });
}
