import 'dart:convert';
import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../l10n/l10n.dart';
import 'download.dart';

/// 표 → CSV 문자열(erp-web downloadCsv 와 같은 규칙).
/// - 칸에 쉼표 · 따옴표 · 줄바꿈이 있으면 큰따옴표로 감싸고 안의 `"` 는 `""`.
/// - formula injection 방지: `=` `+` `-` `@` 탭 · CR 로 시작하는 칸은 앞에 `'` 를 붙인다(스프레드시트가 수식으로 읽지 않게).
/// - 줄 끝 CRLF. null 은 빈 칸.
String toCsv(List<String> header, Iterable<List<Object?>> rows) {
  String cell(Object? v) {
    var s = v == null ? '' : '$v';
    if (s.isNotEmpty && '=+-@\t\r'.contains(s[0])) s = "'$s";
    if (s.contains(RegExp(r'[",\r\n]'))) s = '"${s.replaceAll('"', '""')}"';
    return s;
  }

  final b = StringBuffer()..write(header.map(cell).join(','))..write('\r\n');
  for (final r in rows) {
    b..write(r.map(cell).join(','))..write('\r\n');
  }
  return b.toString();
}

/// UTF-8 BOM + CSV 바이트(Excel 이 한글을 깨지 않게)
Uint8List csvBytes(String csv) => Uint8List.fromList([0xEF, 0xBB, 0xBF, ...utf8.encode(csv)]);

/// CSV 파일로 저장(web = 브라우저 저장, Android = 앱 Downloads 폴더). 저장 결과를 SnackBar 로 알린다.
Future<void> exportCsv(BuildContext context, String filename, List<String> header, Iterable<List<Object?>> rows) async {
  final rowList = rows.toList();
  final m = ScaffoldMessenger.maybeOf(context);
  final t = context.l10n;
  final saved = await saveBytes(csvBytes(toCsv(header, rowList)), filename, 'text/csv;charset=utf-8');
  m?.showSnackBar(SnackBar(
    content: Text(saved == null
        ? t.fileSaveUnsupported
        : (saved == filename ? t.csvSaved(filename, rowList.length) : t.csvSavedAt(filename, '${rowList.length}', saved))),
  ));
}
