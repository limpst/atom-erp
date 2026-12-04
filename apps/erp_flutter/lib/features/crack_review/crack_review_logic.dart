// AI 균열 검토 화면의 순수 계산(화면 · 서버 없이 시험) — 오버레이 좌표 · 수정 diff · 결함 초안 op · 학습 경로 문구.
import 'package:uuid/uuid.dart';

import '../../api/fld_api.dart';
import '../../api/http_client.dart';
import '../../l10n/l10n.dart' show AppLocale;

/// 정규화 사각형(이미지 폭 · 높이 기준 0~1)
class NormRect {
  const NormRect(this.left, this.top, this.right, this.bottom);
  final double left, top, right, bottom;
  double get width => right - left;
  double get height => bottom - top;
  @override
  bool operator ==(Object other) =>
      other is NormRect && other.left == left && other.top == top && other.right == right && other.bottom == bottom;
  @override
  int get hashCode => Object.hash(left, top, right, bottom);
  @override
  String toString() => 'NormRect($left, $top, $right, $bottom)';
}

double _clamp01(double v) => v < 0 ? 0 : (v > 1 ? 1 : v);

/// 제안 geometry → 정규화 사각형. 워커 bbox 는 (r0, c0, r1, c1) = (위 행, 왼쪽 열, 아래 행, 오른쪽 열) px.
/// type 'image'(사진 전체 제안) · 크기 모름 · 형식 오류 → null(오버레이 없이 사진 단위 표시).
NormRect? bboxToNorm(Object? geometry, num? imageWidth, num? imageHeight) {
  final g = asJson(geometry);
  if (g['type'] != 'bbox' || imageWidth == null || imageHeight == null || imageWidth <= 0 || imageHeight <= 0) return null;
  final px = g['px'];
  if (px is! List || px.length != 4 || px.any((v) => v is! num)) return null;
  final r0 = (px[0] as num).toDouble(), c0 = (px[1] as num).toDouble(), r1 = (px[2] as num).toDouble(), c1 = (px[3] as num).toDouble();
  final w = imageWidth.toDouble(), h = imageHeight.toDouble();
  final l = _clamp01(c0 / w), t = _clamp01(r0 / h), r = _clamp01(c1 / w), b = _clamp01(r1 / h);
  if (r <= l || b <= t) return null;
  return NormRect(l, t, r, b);
}

/// 수정 대화상자 값 → 서버 DecisionRequest.modified (바뀐 항목만, 서버 EDITABLE 키).
/// bbox 칸은 "r0,c0,r1,c1" 문자열. 숫자는 서버가 BigDecimal 로 받는다.
Map<String, dynamic> modifiedFields(Json suggestion, Map<String, dynamic> form) {
  final out = <String, dynamic>{};
  num? n(Object? v) => v is num ? v : num.tryParse('${v ?? ''}'.trim());
  String? s(Object? v) {
    final t = '${v ?? ''}'.trim();
    return t.isEmpty ? null : t;
  }

  final w = n(form['widthMaxMm']);
  if (w != null && w != n(suggestion['width_max_mm'])) out['widthMaxMm'] = w;
  final l = n(form['lengthM']);
  if (l != null && l != n(suggestion['length_m'])) out['lengthM'] = l;
  final dt = s(form['defectType']);
  if (dt != null && dt != suggestion['defect_type']) out['defectType'] = dt;
  final cp = s(form['crackPattern']);
  if (cp != null && cp != suggestion['crack_pattern']) out['crackPattern'] = cp;
  final ds = s(form['description']);
  if (ds != null && ds != suggestion['description']) out['description'] = ds;
  final bb = s(form['bbox']);
  if (bb != null) {
    final parts = bb.split(',').map((e) => int.tryParse(e.trim())).toList();
    final old = asJson(suggestion['geometry'])['px'];
    if (parts.length == 4 && parts.every((e) => e != null) && '$old'.replaceAll(' ', '') != '[${parts.join(',')}]') {
      out['geometry'] = {'type': 'bbox', 'px': parts};
    }
  }
  return out;
}

/// "r0,c0,r1,c1" 표시 문자열(수정 대화상자 기본값)
String bboxText(Object? geometry) {
  final px = asJson(geometry)['px'];
  return px is List ? px.join(',') : '';
}

/// AIP 결함 유형 → FLD 결함 유형 코드(서버 DefectTypes, ⚠️ 초기안 코드표)
const aipToFldType = <String, String>{
  'CRACK': 'CRK', 'SPALL': 'SPA', 'SCALING': 'SPL', 'EFFLORESCENCE': 'EFF', 'REBAR': 'RBX', 'LEAK': 'LEK',
};

/// 수락 · 수정된 제안의 최종 값(제안 값 위에 수정 diff 의 "바뀐 뒤" 값)
Json decidedValues(Json suggestion, Json? feedback) {
  final v = <String, dynamic>{
    'defectType': suggestion['defect_type'],
    'widthMaxMm': suggestion['width_max_mm'],
    'lengthM': suggestion['length_m'],
    'areaM2': suggestion['area_m2'],
    'description': suggestion['description'],
  };
  final diff = asJson(feedback?['diff']);
  diff.forEach((k, pair) {
    if (pair is List && pair.length == 2) v[k] = pair[1];
  });
  return v;
}

/// 결함 초안 op 묶음(FLD push): DefectCreated + 측정값(method AI) + 메모(DefectAttributesSet).
/// 도면 위치는 사진에서 알 수 없어 시트 가운데 점(0.5, 0.5)으로 두고 메모에 "현장 앱에서 보정" 을 남긴다.
List<FldOp> draftOps({
  required String defectId,
  required String zoneId,
  required Json suggestion,
  Json? feedback,
  required HlcClock clock,
  String? locationNodeId,
  DateTime? now,
  String Function()? idGen,
  String? memoExtra, // 진입 파라미터(드론 프레임 위치 메타 등) — 메모 끝에 붙인다
}) {
  final gen = idGen ?? const Uuid().v4;
  final v = decidedValues(suggestion, feedback);
  final type = aipToFldType['${v['defectType']}'] ?? 'CRK';
  final at = (now ?? DateTime.now()).toUtc().toIso8601String();
  FldOp op(String t, Json p) => FldOp(opId: gen(), defectId: defectId, eventType: t, hlc: clock.next(), payload: p);
  Json measured(String item, Object value, String unit) => {'item': item, 'value': value, 'unit': unit, 'method': 'AI', 'measuredAt': at};
  num? n(Object? x) => x is num ? x : num.tryParse('${x ?? ''}');
  return [
    op('DefectCreated', {
      'zoneId': zoneId,
      'typeCode': type,
      'geomNorm': {'type': 'Point', 'coords': [0.5, 0.5]},
      if (locationNodeId != null && locationNodeId.isNotEmpty) 'locationNodeId': locationNodeId,
    }),
    if (n(v['widthMaxMm']) != null && type == 'CRK') op('DefectMeasured', measured('width_mm', n(v['widthMaxMm'])!, 'mm')),
    if (n(v['lengthM']) != null && (type == 'CRK' || type == 'RBX')) op('DefectMeasured', measured('length_m', n(v['lengthM'])!, 'm')),
    if (n(v['areaM2']) != null && type != 'CRK' && type != 'RBX') op('DefectMeasured', measured('area_m2', n(v['areaM2'])!, 'm2')),
    // 메모는 서버(FLD 결함)에 저장되는 자료라 화면 언어로 바꾸지 않는다(한국어 원문 그대로)
    op('DefectAttributesSet', {
      'fields': {
        'memo': 'AI 제안 ${'${suggestion['id']}'.split('-').first} 에서 만든 결함 초안 — 도면 위치는 현장 앱에서 보정'
            '${v['description'] == null ? '' : ' · ${v['description']}'}'
            '${memoExtra == null || memoExtra.isEmpty ? '' : ' · $memoExtra'}',
      },
    }),
  ];
}

/// 학습 데이터 경로 단계 표시 — 현재 화면 언어(AppLocale, docs/I18N.md). ko 는 예전 값 그대로
Map<String, String> get trainingStageLabel {
  final t = AppLocale.strings;
  return {
    'UNDECIDED': t.crackStageUndecided,
    'NOT_QUEUED': t.crackStageNotQueued,
    'LABEL_QUEUE': t.crackStageLabelQueue,
    'ADJUDICATED': t.crackStageAdjudicated,
    'DISCARDED': t.crackStageDiscarded,
    'COMMITTED': t.crackStageCommitted,
  };
}

Map<String, String> get trainingBlockerLabel {
  final t = AppLocale.strings;
  return {
    'NO_PROJECT_CONSENT': t.crackBlockerNoConsent,
    'BLUR_NOT_DONE': t.crackBlockerBlur,
    'ACCEPT_NOT_SAMPLED': t.crackBlockerSample,
  };
}

/// Job 이 끝났는가(더 기다릴 필요 없음). FAILED · PREEMPTED 는 서버가 다시 큐에 넣으므로 끝이 아니다
bool jobFinished(Object? status) => const {'SUCCEEDED', 'DEAD', 'CANCELLED'}.contains('$status');
