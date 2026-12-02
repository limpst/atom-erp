import 'dart:typed_data';

import '../../api/fld_api.dart';
import '../../api/http_client.dart';

/// "AI 균열 검토" 화면 기기 ID — 결함 초안 push 의 deviceId(현장 앱 기기와 구분)
const String kCrackReviewDeviceId = '00000000-0000-7000-8000-0000000ac0a1';

/// AI 균열 검토 화면이 부르는 서버 API(aip 기존 Job · 제안 · 결정 + 이번에 더한 사진 원본 · 사진별 Job · 검토 묶음 · 결함 연결)
class CrackReviewApi {
  CrackReviewApi(this.c);
  final ApiClient c;

  Future<List<Json>> rounds(String projectId) => c.list('/fld/rounds', {'projectId': projectId});
  Future<Json> round(String roundId) => c.obj('/fld/rounds/$roundId');
  Future<List<Json>> photos(String roundId) => c.list('/fld/rounds/$roundId/photos');

  /// 균열 검출 Job(CRACK_DETECT → CRACK_MEASURE 체인). 사진은 서버 저장 원본만 분석(AIP-03)
  Future<Json> requestDetect({required String projectId, required String attachmentId, required String sha256}) async =>
      asJson(await c.post('/aip/jobs', {
        'serviceCode': 'CRACK_DETECT',
        'priority': 1,
        'projectId': projectId,
        'inputs': [
          {'attachmentId': attachmentId, 'sha256': sha256}
        ],
        'params': {
          'chain': ['CRACK_MEASURE'],
          'minConfidence': 0.35,
        },
      }));

  Future<List<Json>> photoJobs(String attachmentId) => c.list('/aip/photos/$attachmentId/jobs');
  Future<List<Json>> suggestions(String attachmentId) => c.list('/aip/photos/$attachmentId/suggestions');
  Future<Json> review(String suggestionId) => c.obj('/aip/suggestions/$suggestionId/review');

  /// 사진 원본(이미지 바이트). 서버는 image/* 로 답하고 오류는 problem+json
  Future<Uint8List> image(String attachmentId) async {
    final r = await c.request('GET', '/aip/photos/$attachmentId/image', accept: 'image/*, application/problem+json', asBytes: true);
    return r.bytes ?? Uint8List(0);
  }

  Future<Json> decide(String suggestionId, String decision, {String? reasonCode, Map<String, dynamic>? modified}) async =>
      asJson(await c.post('/aip/suggestions/$suggestionId/decision', {
        'decision': decision,
        'reasonCode': reasonCode,
        if (modified != null && modified.isNotEmpty) 'modified': modified,
      }));

  Future<Json> linkDefect(String suggestionId, String defectId) async =>
      asJson(await c.post('/aip/suggestions/$suggestionId/defect-link', {'defectId': defectId}));

  /// 결함 초안 push — 결과 results[] 가 모두 ACCEPTED · DUPLICATE 여야 연결한다
  Future<Json> pushDraft(String roundId, List<FldOp> ops) async =>
      asJson(await c.post('/fld/sync/push', PushRequest(deviceId: kCrackReviewDeviceId, roundId: roundId, ops: ops).toJson()));
}
