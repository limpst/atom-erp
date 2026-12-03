import 'http_client.dart';

/// 해외 · 다국어 지원(Notion 설계 아이디어 H, 2026-12-03) — RPT 보고서 언어 · 용어집 · 미리보기 + CST 통화 · 환율.
/// 공유 파일(module_apis.dart · core_api.dart)을 고치지 않으려고 따로 둔다. `RptI18nApi(context.api.client)` 처럼 만든다.
class RptI18nApi {
  RptI18nApi(this.c);
  final ApiClient c;

  /// 언어별 용어집 요약(언어 · 이름 · 판 · 검수 상태 · 대체 언어 · 빠진 키 수)
  Future<List<Json>> glossaries() => c.list('/rpt/glossaries');
  Future<Json> glossary(String language) => c.obj('/rpt/glossaries/$language');

  /// 리비전 언어 지정(DRAFT · SNAPSHOT_FROZEN · COMPOSING). COMPOSING 이면 서버가 그 언어로 다시 compose 한다.
  Future<Json> setLanguage(String revId, String language) async =>
      asJson(await c.put('/rpt/revisions/$revId/language', {'language': language}, etagFrom: '/rpt/revisions/$revId'));

  /// HWPX 를 그 언어 템플릿으로 바인딩해 본 글자(저장하지 않음)
  Future<Json> preview(String revId, {String? language}) =>
      c.obj('/rpt/revisions/$revId/preview', {'language': language});
}

/// CST 통화 · 환율(수동 입력) · 계약 통화 · 외화 원가 · KRW/원통화 두 벌 보기
class CstFxApi {
  CstFxApi(this.c);
  final ApiClient c;

  Future<List<Json>> currencies() => c.list('/cst/currencies');
  Future<List<Json>> fxRates({String? currency, String? from, String? to}) =>
      c.list('/cst/fx-rates', {'currency': currency, 'from': from, 'to': to});
  Future<Json> registerFx(Json body) async => asJson(await c.post('/cst/fx-rates', body));
  Future<Json> effective(String currency, String date) =>
      c.obj('/cst/fx-rates/effective', {'currency': currency, 'date': date});
  Future<Json> setContractCurrency(String projectId, Json rev, Json body) async => asJson(await c.put(
      '/cst/projects/$projectId/budget-revisions/${rev['id']}/contract-currency', body,
      ifMatch: vTag(rev['version'])));
  Future<Json> postForeignCost(String projectId, Json body) async =>
      asJson(await c.post('/cst/projects/$projectId/ledger/foreign-costs', body));
  Future<Json> currencyView(String projectId, {String? asOf}) =>
      c.obj('/cst/projects/$projectId/currency-view', {'asOf': asOf});

  /// 외화환산손익(미실현) 평가 실행(재무 · 경영지원) — body {valuationDate, projectId?, currency?, note?}.
  /// 응답 {valuationDate, trigger, posted, results[{projectId, projectNo, currency, status, message?, revaluation?}]}
  Future<Json> runRevaluation(Json body) async => asJson(await c.post('/cst/fx-revaluations:run', body));

  /// 평가 기록 전체(EXEC · FIN · ADMIN · AUDITOR · SYSADMIN)
  Future<List<Json>> revaluations({String? projectId, String? currency, String? from, String? to}) =>
      c.list('/cst/fx-revaluations', {'projectId': projectId, 'currency': currency, 'from': from, 'to': to});

  /// 프로젝트 평가 기록(PM 은 투입 프로젝트만 읽기)
  Future<List<Json>> projectRevaluations(String projectId) => c.list('/cst/projects/$projectId/fx-revaluations');
}

/// 평가 실행 결과 상태 → 한국어
const revaluationStatusLabel = <String, String>{
  'POSTED': '기록',
  'UNCHANGED': '이미 평가(같은 날)',
  'SKIPPED_EARLIER': '건너뜀(이전 평가일보다 이름)',
  'SKIPPED_NO_RATE': '건너뜀(환율 없음)',
  'NOT_FOREIGN': '외화 계약 아님',
};

/// 평가 실행 결과 요약 한 줄 — "기록 2 · 이미 평가 1 · 건너뜀 1"
String revaluationSummary(Json r) {
  final results = (r['results'] as List? ?? const []).whereType<Map>().toList();
  final posted = results.where((x) => x['status'] == 'POSTED').length;
  final same = results.where((x) => x['status'] == 'UNCHANGED').length;
  final skipped = results.length - posted - same;
  return '평가일 ${r['valuationDate']} — 기록 $posted · 이미 평가 $same · 건너뜀 $skipped';
}

/// ISO 4217 소수 자릿수(서버 /cst/currencies 와 같은 값 — 화면 형식용). 모르는 통화는 2.
int minorDigits(String? currency) => const {'KRW': 0, 'VND': 0, 'JPY': 0, 'USD': 2, 'KGS': 2, 'EUR': 2}[currency] ?? 2;

/// 통화 금액 표시: 자릿수 고정 + 천 단위 쉼표 + 통화 코드
String fmtCurrency(Object? v, String? currency) {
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
