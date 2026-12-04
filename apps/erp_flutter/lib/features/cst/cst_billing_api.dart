import 'dart:convert';
import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart';
import '../../l10n/formats.dart' show formatKrw, localizeDigits;
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';

/// CST 청구 · 수금 · 통장 대사 · 독촉 API(docs/CST_BILLING_COLLECTION_DESIGN.md §10, 서버 BillingController · DunningController).
/// erp-web `src/api/core.ts` 의 cstBillingApi 와 같은 경로 · 본문. core_api.dart 는 공유 파일이라 이 화면 전용 client 를 여기에 둔다(2026-12-03 묶음 T).
class CstBillingApi {
  CstBillingApi(this.c);
  final ApiClient c;

  // ---------------------------------------------------------------- 미수 · aging
  Future<List<Json>> aging(String asOf) => c.list('/cst/receivables/aging', {'asOf': asOf});
  Future<List<Json>> openItems(String asOf) => c.list('/cst/receivables/open-items', {'asOf': asOf});

  // ---------------------------------------------------------------- 짝 후보 · 배분 제안(FIN) · 확정/반려(EXEC · ADMIN, 제안자 ≠ 확정자)
  Future<List<Json>> candidates(String asOf, int minScore) => c.list('/cst/allocations/candidates', {'asOf': asOf, 'minScore': minScore});
  Future<Json> propose(String invoiceId, String receiptId, num amountKrw) async =>
      asJson(await c.post('/cst/allocations:propose', {'invoiceId': invoiceId, 'receiptId': receiptId, 'amountKrw': amountKrw}));
  Future<List<Json>> pendingProposals() => c.list('/cst/inbox/allocation-proposals');
  Future<Json> confirmProposal(String id) async => asJson(await c.post('/cst/allocation-proposals/$id:confirm'));
  Future<Json> rejectProposal(String id, String reason) async => asJson(await c.post('/cst/allocation-proposals/$id:reject', {'reason': reason}));

  // ---------------------------------------------------------------- 통장 명세 · 줄 분류
  /// 통장 명세 파일(CSV · XLSX, 50 MB 이하) multipart 업로드 → StatementUploadResult.
  /// [idempotencyKey] 는 미리보기 1번에 1개 — 확정을 두 번 눌러도(재전송) 서버가 한 번만 처리한다.
  Future<Json> uploadStatement(String filename, Uint8List bytes, String bankAccount, {String? idempotencyKey}) async {
    final boundary = '----atomerp${DateTime.now().microsecondsSinceEpoch}';
    final body = BytesBuilder()
      ..add(utf8.encode('--$boundary\r\nContent-Disposition: form-data; name="file"; filename="${filename.replaceAll('"', '')}"\r\n'
          'Content-Type: application/octet-stream\r\n\r\n'))
      ..add(bytes)
      ..add(utf8.encode('\r\n--$boundary--\r\n'));
    final r = await c.request('POST', '/cst/receipts:upload',
        query: {'bankAccount': bankAccount}, rawBody: body.toBytes(), contentType: 'multipart/form-data; boundary=$boundary', idempotencyKey: idempotencyKey);
    return asJson(r.data);
  }

  Future<List<Json>> bankLines(String from, String to, {required bool unclassifiedOnly, String? direction}) =>
      c.list('/cst/bank-lines', {'from': from, 'to': to, 'unclassifiedOnly': unclassifiedOnly, 'direction': direction});
  Future<List<String>> bankLineAccounts() async => [for (final a in (await c.get('/cst/bank-lines/accounts') as List? ?? const [])) '$a'];
  Future<Json> classifyLine(String id, String acct, {bool force = false, String? reason}) async =>
      asJson(await c.post('/cst/bank-lines/$id:classify', {'acct': acct, 'force': force, 'reason': reason}));

  // ---------------------------------------------------------------- 독촉(4-eyes: 초안 FIN · 결재 EXEC/ADMIN 이고 초안 작성자 ≠ 결재자)
  Future<Json> dunningRun(String asOf) async => asJson(await c.post('/cst/dunning:run', {'asOf': asOf}));
  Future<List<Json>> dunningNotices({String? status}) => c.list('/cst/dunning/notices', {'status': status});
  Future<Json> dunningApprove(String id) async => asJson(await c.post('/cst/dunning/notices/$id:approve'));
  Future<Json> dunningSent(String id, String channel) async => asJson(await c.post('/cst/dunning/notices/$id:sent', {'channel': channel}));
  Future<Json> dunningHold(String invoiceId, String reason) async => asJson(await c.post('/cst/dunning/invoices/$invoiceId:hold', {'reason': reason}));
}

extension CstBillingApiCtx on BuildContext {
  CstBillingApi get cstBilling => CstBillingApi(api.client);
}

// ------------------------------------------------------------------ 순수 함수(단위 시험 대상)

const agingBuckets = ['A_0_30', 'B_31_60', 'C_61_90', 'D_91_180', 'E_181_PLUS'];

/// 90일 초과 = 독촉 대상 구간
bool isOverdueBucket(Object? b) => b == 'D_91_180' || b == 'E_181_PLUS';

String agingLabel(AppLocalizations t, Object? b) => switch (b) {
      'A_0_30' => t.cstAgingA,
      'B_31_60' => t.cstAgingB,
      'C_61_90' => t.cstAgingC,
      'D_91_180' => t.cstAgingD,
      'E_181_PLUS' => t.cstAgingE,
      _ => '$b',
    };

/// 억 원 표시(소수 1자리). 계산은 서버 값(원)만 쓰고 여기서는 보여 주기만 한다(erp-web fmtEok 와 같음).
/// en · vi 는 "억" 단위가 없다. 예전에는 "KRW 0.0 × 100M" 처럼 억을 직역해 읽기 어려웠다(Android 점검 결함 G, 묶음 AB).
/// 그래서 en · vi 는 백만 단위(M · triệu, 소수 1자리 · 끝 .0 생략, 언어별 구분자)로 보이고, 0 은 통화 금액("KRW 0" · "0 KRW")으로 보인다.
String fmtEok(AppLocalizations t, num v) {
  final lang = t.localeName;
  if (lang == 'ko') return t.cstEok((v / 1e8).toStringAsFixed(1));
  if (v == 0) return formatKrw(0, lang: lang);
  var fixed = (v / 1e6).toStringAsFixed(1);
  if (fixed.endsWith('.0')) fixed = fixed.substring(0, fixed.length - 2);
  return t.cstMillionKrw(localizeDigits(fixed, lang));
}

num _n(Object? v) => v is num ? v : (num.tryParse('$v') ?? 0);

/// aging 막대 한 줄
class AgingBar {
  const AgingBar(this.bucket, this.count, this.openKrw, this.pct);
  final String bucket;
  final int count;
  final num openKrw;
  final int pct;
}

/// aging 막대의 너비(%) — 가장 큰 구간을 100 으로. 서버에 없는 구간은 0 으로 채워 5줄을 늘 보인다(erp-web agingBars 와 같음).
List<AgingBar> agingBars(List<Json> rows) {
  final by = {for (final r in rows) '${r['bucket']}': r};
  var max = 1.0;
  for (final r in rows) {
    final o = _n(r['openKrw']).toDouble();
    if (o > max) max = o;
  }
  return [
    for (final b in agingBuckets)
      AgingBar(b, _n(by[b]?['invoiceCount']).toInt(), _n(by[b]?['openKrw']), (_n(by[b]?['openKrw']) / max * 100).round()),
  ];
}

/// aging 합계: (미수 합계, 90일 초과 합계, 청구 건수)
(num, num, int) agingTotals(List<Json> rows) {
  num total = 0, overdue = 0;
  var count = 0;
  for (final r in rows) {
    total += _n(r['openKrw']);
    if (isOverdueBucket(r['bucket'])) overdue += _n(r['openKrw']);
    count += _n(r['invoiceCount']).toInt();
  }
  return (total, overdue, count);
}

/// 오늘 yyyy-MM-dd(기기 날짜) — 미수 화면 기준일 기본값(묶음 AB, Android 점검 결함 G).
/// 독촉 화면은 묶음 AG(2026-12-04 사용자 결정)에서 [lastDayOfPrevMonth](월 마감 기준)로 되돌렸다. 기준일을 바꾸면 그 날로 다시 계산한다.
String todayYmd([DateTime? now]) {
  final n = now ?? DateTime.now();
  return '${n.year.toString().padLeft(4, '0')}-${n.month.toString().padLeft(2, '0')}-${n.day.toString().padLeft(2, '0')}';
}

/// 지난달 말일 yyyy-MM-dd(같은 기준일이면 언제 계산해도 같은 숫자) — 독촉 화면 기준일 기본값(월 마감 기준, 묶음 AG)
String lastDayOfPrevMonth([DateTime? now]) {
  final n = now ?? DateTime.now();
  final d = DateTime(n.year, n.month, 0);
  return '${d.year}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';
}

/// 그 달 1일 yyyy-MM-01
String firstDayOfMonth(String d) => '${d.substring(0, 7)}-01';

bool isIsoDate(String s) => RegExp(r'^\d{4}-\d{2}-\d{2}$').hasMatch(s) && DateTime.tryParse(s) != null;

/// 독촉 상태별 건수 · 미수 합계(원) — 서버 숫자를 세기만 한다(erp-web summarize 와 같음)
Map<String, (int, num)> summarizeDunning(List<Json> rows) {
  final out = <String, (int, num)>{for (final s in const ['DRAFT', 'APPROVED', 'SENT', 'CANCELLED']) s: (0, 0)};
  for (final r in rows) {
    final s = '${r['status']}';
    final cur = out[s] ?? (0, 0);
    out[s] = (cur.$1 + 1, cur.$2 + _n(r['openKrw']));
  }
  return out;
}

// ------------------------------------------------------------------ 통장 명세 미리보기(서버에 보내기 전, 기기에서만)

const statementMaxBytes = 50 * 1024 * 1024;

/// 파일 이름으로 형식 추정(서버도 내용으로 다시 판별한다)
String statementKind(String filename) {
  final f = filename.toLowerCase();
  if (f.endsWith('.xlsx') || f.endsWith('.xls')) return 'XLSX';
  return 'CSV';
}

String fmtBytes(int n) => n < 1024 ? '$n B' : (n < 1024 * 1024 ? '${(n / 1024).toStringAsFixed(1)} KB' : '${(n / 1024 / 1024).toStringAsFixed(1)} MB');

/// CSV 한 줄 → 칸(큰따옴표 · "" 이스케이프 처리)
List<String> splitCsvLine(String line) {
  final out = <String>[];
  final b = StringBuffer();
  var q = false;
  for (var i = 0; i < line.length; i++) {
    final ch = line[i];
    if (q) {
      if (ch == '"') {
        if (i + 1 < line.length && line[i + 1] == '"') {
          b.write('"');
          i++;
        } else {
          q = false;
        }
      } else {
        b.write(ch);
      }
    } else if (ch == '"') {
      q = true;
    } else if (ch == ',') {
      out.add(b.toString());
      b.clear();
    } else {
      b.write(ch);
    }
  }
  out.add(b.toString());
  return out;
}

/// 미리보기 결과: utf8 = UTF-8 로 읽혔나(아니면 EUC-KR 등 — 서버가 판별), rows = 처음 [maxRows] 줄의 칸
class StatementPreview {
  const StatementPreview(this.kind, this.utf8Ok, this.rows);
  final String kind;
  final bool utf8Ok;
  final List<List<String>> rows;
}

StatementPreview previewStatement(String filename, Uint8List bytes, {int maxRows = 10}) {
  final kind = statementKind(filename);
  if (kind != 'CSV') return StatementPreview(kind, true, const []);
  var data = bytes;
  if (data.length >= 3 && data[0] == 0xEF && data[1] == 0xBB && data[2] == 0xBF) data = Uint8List.sublistView(data, 3);
  String text;
  try {
    text = utf8.decode(data);
  } on FormatException {
    return StatementPreview(kind, false, const []);
  }
  final lines = const LineSplitter().convert(text).where((l) => l.trim().isNotEmpty).take(maxRows);
  return StatementPreview(kind, true, [for (final l in lines) splitCsvLine(l)]);
}

// ------------------------------------------------------------------ 409 처리

/// 서버 호출 + 결과 알림. 409(다른 사람이 먼저 처리 · 상태가 바뀜)면 오류 대신 "목록을 다시 읽었습니다" 를 알리고 [reload] 한다.
/// 그 밖의 오류는 공용 [act] 와 같은 빨간 SnackBar. 성공하면 [ok] 문구와 [then].
Future<T?> actOr409<T>(BuildContext context, Future<T> Function() fn, {required String Function(T r) ok, VoidCallback? then, required VoidCallback reload}) async {
  final m = ScaffoldMessenger.maybeOf(context);
  final t = context.l10n;
  final scheme = Theme.of(context).colorScheme;
  try {
    final r = await fn();
    m?.showSnackBar(SnackBar(content: Text(ok(r))));
    then?.call();
    return r;
  } on ProblemError catch (e) {
    if (e.status != 409) return _fail<T>(m, scheme, t, e);
    m?.showSnackBar(SnackBar(key: const ValueKey('cst-409'), content: Text(t.cstConflictReloaded(problemSnack(t, e))), duration: const Duration(seconds: 6)));
    reload();
    return null;
  } catch (e) {
    return _fail<T>(m, scheme, t, e);
  }
}

T? _fail<T>(ScaffoldMessengerState? m, ColorScheme scheme, AppLocalizations t, Object e) {
  m?.showSnackBar(SnackBar(
    backgroundColor: scheme.error,
    content: Text(problemSnack(t, e), style: TextStyle(color: scheme.onError)),
    duration: const Duration(seconds: 6),
  ));
  return null;
}
