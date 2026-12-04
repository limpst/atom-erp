import 'dart:convert';
import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import 'hrq_l10n.dart';

/// 장애 정보 · 월 임금 입력 + CSV 일괄 업로드 API(서버 V0079 · /api/v1/hrq, 2026-12-03 묶음 Q).
/// module_apis.dart 는 공유 파일이라 이 화면들 전용 client 를 여기에 둔다.
/// 장애 정보 조회(목록 · 상세 · 근거 문서 받기)는 부를 때마다 서버 감사 로그 VIEW_PII 가 남는다.
class HrqInputApi {
  HrqInputApi(this.c);
  final ApiClient c;

  // ---------------------------------------------------------------- 장애 정보
  Future<List<Json>> disabilityList() => c.list('/hrq/disability-profiles');
  Future<Json> disabilityDetail(String empId) => c.obj('/hrq/employees/$empId/disability');
  Future<Json> registerDisability(String empId, Json body) async => asJson(await c.post('/hrq/employees/$empId/disability', body));
  Future<Json> updateDisability(String empId, Json body) async => asJson(await c.put('/hrq/employees/$empId/disability', body));
  Future<Json> endDisability(String empId, Json body) async => asJson(await c.post('/hrq/employees/$empId/disability:end', body));

  /// 근거 문서(PDF · PNG · JPEG, 5 MB 이하) multipart 업로드 → {id, mimeType, sizeBytes, sha256}
  Future<Json> uploadEvidence(String empId, String filename, Uint8List bytes) async {
    final boundary = '----atomerp${DateTime.now().microsecondsSinceEpoch}';
    final body = BytesBuilder()
      ..add(utf8.encode('--$boundary\r\nContent-Disposition: form-data; name="file"; filename="${filename.replaceAll('"', '')}"\r\n'
          'Content-Type: application/octet-stream\r\n\r\n'))
      ..add(bytes)
      ..add(utf8.encode('\r\n--$boundary--\r\n'));
    final r = await c.request('POST', '/hrq/employees/$empId/disability/evidence',
        rawBody: body.toBytes(), contentType: 'multipart/form-data; boundary=$boundary');
    return asJson(r.data);
  }

  String evidencePath(String empId, String evidenceId) => '/hrq/employees/$empId/disability/evidence/$evidenceId';

  // ---------------------------------------------------------------- 월 임금
  Future<List<Json>> wages(String ym) => c.list('/hrq/wages', {'ym': ym});
  Future<List<Json>> wageRevisions(String empId, String ym) => c.list('/hrq/employees/$empId/wages/$ym/revisions');
  Future<Json> registerWage(String empId, Json body) async => asJson(await c.post('/hrq/employees/$empId/wages', body));
  Future<Json> correctWage(String empId, String ym, Json body) async => asJson(await c.post('/hrq/employees/$empId/wages/$ym:correct', body));

  // ---------------------------------------------------------------- CSV
  /// kind: WAGE → /hrq/wages/imports, DISABILITY → /hrq/disability/imports
  static String importBase(String kind) => kind == 'DISABILITY' ? '/hrq/disability/imports' : '/hrq/wages/imports';
  Future<Json> preview(String kind, String csv) async => asJson(await c.post('${importBase(kind)}:preview', {'csv': csv}));
  Future<Json> confirmImport(String kind, String batchId) async => asJson(await c.post('${importBase(kind)}/$batchId:confirm'));
  Future<Json> discardImport(String kind, String batchId) async => asJson(await c.post('${importBase(kind)}/$batchId:discard'));
}

extension HrqInputApiCtx on BuildContext {
  HrqInputApi get hrqInput => HrqInputApi(api.client);
}

// ------------------------------------------------------------------ 표시 · 검사(순수 함수 — 단위 시험 대상)

const severityLabels = HrqLabelMap({'SEVERE': '중증', 'MILD': '경증'}, _severityTr);

String? _severityTr(AppLocalizations t, String c) => switch (c) { 'SEVERE' => t.hrqSevere, 'MILD' => t.hrqMild, _ => null };

const disabilityEventLabels = HrqLabelMap({
  'BASELINE': '기존 값(이력 시작)',
  'REGISTER': '등록',
  'UPDATE': '수정',
  'END': '종료',
}, _eventTr);

String? _eventTr(AppLocalizations t, String c) =>
    switch (c) { 'BASELINE' => t.hrqEvtBaseline, 'REGISTER' => t.hrqRegister, 'UPDATE' => t.hrqEdit, 'END' => t.hrqEnd, _ => null };

const inputSourceLabels = HrqLabelMap({'MANUAL': '화면 입력', 'CSV': 'CSV 업로드', 'SYSTEM': '시스템', 'BASELINE': '기존 값'}, _sourceTr);

String? _sourceTr(AppLocalizations t, String c) =>
    switch (c) { 'MANUAL' => t.hrqSrcManual, 'CSV' => t.hrqSrcCsv, 'SYSTEM' => t.hrqSrcSystem, 'BASELINE' => t.hrqSrcBaseline, _ => null };

const importActionLabels = HrqLabelMap({
  'CREATE': '새로 등록',
  'CORRECT': '정정',
  'REGISTER': '새로 등록',
  'UPDATE': '수정',
  'NOCHANGE': '변경 없음',
  'ERROR': '오류',
}, _actionTr);

String? _actionTr(AppLocalizations t, String c) => switch (c) {
      'CREATE' || 'REGISTER' => t.hrqNewRegister,
      'CORRECT' => t.hrqCorrect,
      'UPDATE' => t.hrqEdit,
      'NOCHANGE' => t.hrqActNoChange,
      'ERROR' => t.hrqError,
      _ => null,
    };

const importKindLabels = HrqLabelMap({'WAGE': '월 임금', 'DISABILITY': '장애 정보'}, _kindTr);

String? _kindTr(AppLocalizations t, String c) => switch (c) { 'WAGE' => t.hrqMonthlyWage, 'DISABILITY' => t.hrqDisabilityInfo, _ => null };

/// CSV 양식 머리 줄 · 예시 행(합성 값)
const wageCsvHeader = ['emp_no', 'year_month', 'paid_amount', 'paid_hours', 'min_wage_exempt', 'exempt_basis', 'basis_note', 'correction_reason'];
const wageCsvExample = ['SW-001', '202611', '2300000', '209', 'false', '', '급여대장 11월', ''];
const disabilityCsvHeader = ['emp_no', 'severity', 'recognized_on', 'valid_to', 'reason'];
const disabilityCsvExample = ['SW-001', 'MILD', '2023-06-01', '', ''];

/// 서버(HrqCsv)와 같은 규칙: 이 글자로 시작하는 칸은 스프레드시트가 수식으로 읽을 수 있어 서버가 거절한다
bool looksLikeFormula(String v) => v.isNotEmpty && '=+-@\t\r'.contains(v[0]);

/// 붙여 넣은 CSV 에서 수식처럼 보이는 칸이 있는 줄 번호(머리 줄 = 1). 미리 알려 주기만 하고 최종 판정은 서버가 한다
List<int> formulaLines(String csv) {
  final out = <int>[];
  final lines = const LineSplitter().convert(csv);
  for (var i = 0; i < lines.length; i++) {
    final cells = lines[i].split(',').map((c) => c.startsWith('"') ? c.substring(1) : c);
    if (cells.any(looksLikeFormula)) out.add(i + 1);
  }
  return out;
}

/// "202611" → "2026-11"
String ymText(Object? ym) {
  final s = '${ym ?? ''}';
  return s.length == 6 ? '${s.substring(0, 4)}-${s.substring(4)}' : s;
}

/// YYYYMM 앞뒤 달
String shiftYm(String ym, int months) {
  final y = int.parse(ym.substring(0, 4)), m = int.parse(ym.substring(4));
  final d = DateTime(y, m + months);
  return '${d.year}${d.month.toString().padLeft(2, '0')}';
}

/// 월 임금 입력 칸 검사(서버와 같은 규칙) — 문제가 없으면 null
String? wageFormProblem({required num? amount, required num? hours, required bool exempt, String? exemptBasis}) {
  final t = AppLocale.strings;
  if (amount == null || amount < 0 || amount != amount.roundToDouble()) return t.hrqWageErrAmount;
  if (hours == null || hours <= 0 || hours > 744) return t.hrqWageErrHours;
  if ((hours * 10) != (hours * 10).roundToDouble()) return t.hrqWageErrHoursDecimal;
  if (exempt && (exemptBasis == null || exemptBasis.trim().isEmpty)) return t.hrqWageErrExemptBasis;
  return null;
}

/// 시간급(원, 반올림) — 화면 미리 보기용. 판정은 서버 값을 쓴다
num? hourlyOf(num? amount, num? hours) => amount == null || hours == null || hours <= 0 ? null : (amount / hours).round();

/// 장애 정보 기간 문장(장애 정도 없이)
String periodText(Json p) {
  final from = p['recognizedOn'];
  final to = p['validTo'];
  return '${from ?? '—'} ~ ${to ?? AppLocale.strings.hrqNoEndDate}';
}
