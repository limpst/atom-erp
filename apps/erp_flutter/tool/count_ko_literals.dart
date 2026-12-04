// lib/ 아래 Dart 파일에서 한글이 들어 있는 문자열 리터럴 수를 센다(주석 제외) — docs/I18N.md "남은 화면" 표 · test/y2_l10n_test.dart.
//
// 쓰는 법(apps/erp_flutter 에서):
//   dart run tool/count_ko_literals.dart                          # lib/features/* 폴더별 표(Markdown)
//   dart run tool/count_ko_literals.dart lib/features/sal lib/api # 고른 폴더만
//   dart run tool/count_ko_literals.dart --files lib/features/hrq  # 파일별
//   dart run tool/count_ko_literals.dart --list lib/features/sal   # 남은 리터럴 줄 번호 · 내용
//
// 센다: '…' · "…" · '''…''' · """…""" · r'…' 리터럴 중 한글(가-힣)이 한 글자라도 있는 것. 보간 `${…}` 안의 리터럴도 따로 센다.
// 세지 않는다: // · /// · /* */ 주석.
// 남겨도 되는 것(서버 코드 값 · 서버 문구 비교 · 합성 데이터 이름 · 한국어 입력 파서)도 리터럴이면 센다. 그래서 "후" 값이 0 이 아닐 수 있다.
import 'dart:io';

final _hangul = RegExp('[가-힣]');

/// (줄 번호, 리터럴 내용) 목록. 보간 안 리터럴은 바깥 리터럴과 따로 나온다.
List<(int, String)> dartStringLiterals(String src) {
  final out = <(int, String)>[];
  final n = src.length;
  var i = 0, line = 1, depth = 0;
  final resumeStack = <(String, bool, int, StringBuffer)>[]; // 보간에서 돌아올 문자열
  final depthStack = <int>[]; // 보간 코드가 시작된 중괄호 깊이

  // 문자열을 읽는다. 끝나면 null, `${` 를 만나면 돌아올 문자열 정보.
  (String, bool, int, StringBuffer)? readString(String quote, bool raw, int startLine, StringBuffer buf) {
    while (i < n) {
      if (src.startsWith(quote, i)) {
        out.add((startLine, buf.toString()));
        i += quote.length;
        return null;
      }
      final c = src[i];
      if (c == '\n') {
        line++;
        if (quote.length == 1) {
          out.add((startLine, buf.toString())); // 닫히지 않은 한 줄 문자열
          return null;
        }
      }
      if (!raw && c == r'\' && i + 1 < n) {
        buf.write(src.substring(i, i + 2));
        i += 2;
        continue;
      }
      if (!raw && src.startsWith(r'${', i)) {
        i += 2;
        return (quote, raw, startLine, buf);
      }
      buf.write(c);
      i++;
    }
    out.add((startLine, buf.toString()));
    return null;
  }

  bool isIdent(String c) => RegExp(r'[A-Za-z0-9_$]').hasMatch(c);

  while (i < n) {
    final c = src[i];
    if (c == '\n') {
      line++;
      i++;
      continue;
    }
    if (src.startsWith('//', i)) {
      final j = src.indexOf('\n', i);
      i = j < 0 ? n : j;
      continue;
    }
    if (src.startsWith('/*', i)) {
      var j = src.indexOf('*/', i + 2);
      j = j < 0 ? n : j + 2;
      line += '\n'.allMatches(src.substring(i, j)).length;
      i = j;
      continue;
    }
    if (c == '{') {
      depth++;
      i++;
      continue;
    }
    if (c == '}') {
      if (depthStack.isNotEmpty && depth == depthStack.last) {
        depthStack.removeLast();
        final (quote, raw, sl, buf) = resumeStack.removeLast();
        buf.write(r'${…}');
        i++;
        final r = readString(quote, raw, sl, buf);
        if (r != null) {
          resumeStack.add(r);
          depthStack.add(depth);
        }
        continue;
      }
      depth--;
      i++;
      continue;
    }
    var raw = false;
    var q = c;
    if ((c == 'r' || c == 'R') && i + 1 < n && (src[i + 1] == "'" || src[i + 1] == '"') && (i == 0 || !isIdent(src[i - 1]))) {
      raw = true;
      i++;
      q = src[i];
    }
    if (q == "'" || q == '"') {
      final quote = src.startsWith(q * 3, i) ? q * 3 : q;
      i += quote.length;
      final r = readString(quote, raw, line, StringBuffer());
      if (r != null) {
        resumeStack.add(r);
        depthStack.add(depth);
      }
      continue;
    }
    i++;
  }
  return out;
}

/// 한글이 들어 있는 리터럴만
List<(int, String)> koLiterals(String src) => [for (final l in dartStringLiterals(src)) if (_hangul.hasMatch(l.$2)) l];

List<File> dartFiles(String path) {
  if (FileSystemEntity.isFileSync(path)) return [File(path)];
  final fs = Directory(path).listSync(recursive: true).whereType<File>().where((f) => f.path.endsWith('.dart')).toList()
    ..sort((a, b) => a.path.compareTo(b.path));
  return fs;
}

/// 폴더(또는 파일) 안 한국어 리터럴 수
int countKoLiterals(String path) => dartFiles(path).fold(0, (s, f) => s + koLiterals(f.readAsStringSync()).length);

void main(List<String> args) {
  var mode = 'folders';
  var targets = args;
  if (args.isNotEmpty && (args.first == '--files' || args.first == '--list')) {
    mode = args.first.substring(2);
    targets = args.sublist(1);
  }
  if (targets.isEmpty) {
    targets = (Directory('lib/features').listSync().whereType<Directory>().map((d) => d.path).toList()..sort());
  }
  if (mode == 'list') {
    for (final t in targets) {
      for (final f in dartFiles(t)) {
        for (final (ln, s) in koLiterals(f.readAsStringSync())) {
          stdout.writeln('${f.path}:$ln: $s');
        }
      }
    }
    return;
  }
  stdout.writeln('| 폴더 · 파일 | 한국어 리터럴 |');
  stdout.writeln('|---|---|');
  var total = 0;
  for (final t in targets) {
    if (mode == 'files') {
      for (final f in dartFiles(t)) {
        final k = koLiterals(f.readAsStringSync()).length;
        total += k;
        stdout.writeln('| `${f.path}` | $k |');
      }
    } else {
      final k = countKoLiterals(t);
      total += k;
      stdout.writeln('| `${t.startsWith('lib/') ? t.substring(4) : t}` | $k |');
    }
  }
  stdout.writeln('| 합계 | $total |');
}
