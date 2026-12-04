import '../../api/http_client.dart';
import '../../l10n/l10n.dart';

/// 묶음 V(2026-12-04): 외화환산손익 → 더존 계정 매핑(V0081) · 환산손익 전표(V0082) · 월 마감 환율 관문(CST-409-041).
/// 서버 CstFxAccountController · PeriodService. 공유 api 파일을 건드리지 않으려고 이 화면 전용 client 를 여기에 둔다.
class CstFxAccountApi {
  CstFxAccountApi(this.c);
  final ApiClient c;

  static const base = '/cst/fx-account-mappings';

  Future<List<Json>> mappings({String? status}) => c.list(base, {if (status != null && status.isNotEmpty) 'status': status});
  Future<Json> effective(String date) => c.obj('$base/effective', {'date': date});
  Future<Json> register(Map<String, dynamic> body) async => asJson(await c.post(base, body));
  Future<Json> approve(String id) async => asJson(await c.post('$base/$id:approve', const <String, dynamic>{}));
  Future<Json> reject(String id, String reason) async => asJson(await c.post('$base/$id:reject', {'reason': reason}));

  /// 평가 1건의 더존 전표 만들기(이미 있으면 그 전표). 매핑이 없으면 422 CST-422-081
  Future<Json> voucher(String revaluationId) async => asJson(await c.post('/cst/fx-revaluations/$revaluationId:voucher', const <String, dynamic>{}));
  Future<List<Json>> vouchers(String revaluationId) => c.list('/cst/fx-revaluations/$revaluationId/vouchers');
}

/// 월 마감 409 오류 코드 — 평가일(그 달 말일) 유효 환율이 없는 외화 통화
const fxCloseRateMissingCode = 'CST-409-041';

/// 409 problem+json 의 missingRates(통화별 · 프로젝트 목록). 다른 오류면 빈 목록
List<Json> missingFxRates(Object error) {
  if (error is! ProblemError || error.code != fxCloseRateMissingCode) return const [];
  final raw = error.problem['missingRates'];
  return raw is List ? [for (final r in raw) if (r is Map) Map<String, dynamic>.from(r)] : const [];
}

/// 통화 한 줄: "CHF — 마지막 환율 2034-01-05(85일 전) · 프로젝트 PRJ-…, PRJ-…" (화면 언어, 묶음 AG)
String missingFxRateLine(Json r) {
  final t = AppLocale.strings;
  final projects = [for (final p in (r['projects'] as List? ?? const [])) if (p is Map) '${p['projectNo'] ?? p['projectId']}'];
  final last = r['latestRateDate'] == null ? t.cstFxaNoRateEntered : t.cstFxaLastRate('${r['latestRateDate']}', '${r['staleDays']}');
  return t.cstFxaMissingRateLine('${r['currency']}', last, projects.join(', '));
}

/// 이익 · 손실 이름(화면 언어). 묶음 AG 부터 const 표가 아니라 getter — 키 순서 · ko 값은 예전과 같다.
Map<String, String> get fxGainLossLabel {
  final t = AppLocale.strings;
  return {'GAIN': t.cstFxaRoleGain, 'LOSS': t.cstFxaRoleLoss};
}

/// 계정 역할(묶음 AA, 서버 V0088 account_role) — 이익 · 손실 + 상대 계정(평가 대상 외화 자산)
Map<String, String> get fxAccountRoleLabel => {...fxGainLossLabel, 'COUNTER_ASSET': AppLocale.strings.cstFxaRoleCounterAsset};

/// 행의 계정 역할 — 새 칸 accountRole, 옛 서버 응답이면 gainLoss
String? fxAccountRoleOf(Map<String, dynamic> r) => (r['accountRole'] ?? r['gainLoss']) as String?;

/// 계정 역할 표시 이름(모르는 값은 그대로)
String fxAccountRoleText(Map<String, dynamic> r) => fxAccountRoleLabel[fxAccountRoleOf(r)] ?? fxAccountRoleOf(r) ?? '';

/// 매핑 상태 이름(화면 언어)
Map<String, String> get fxMappingStatusLabel {
  final t = AppLocale.strings;
  return {'PENDING': t.cstFxaStPending, 'APPROVED': t.cstFxaStApproved, 'REJECTED': t.cstFxaStRejected};
}
