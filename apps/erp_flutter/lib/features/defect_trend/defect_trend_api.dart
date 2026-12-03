import '../../api/http_client.dart';

/// 결함 계보(회차별 같은 균열) 서버 API — /api/v1/fld (V0061 · 승계 상태 5종 V0077)
class DefectTrendApi {
  DefectTrendApi(this.c);
  final ApiClient c;

  Future<List<Json>> buildings() => c.list('/fac/buildings', {'size': 200});
  Future<List<Json>> lineages(String buildingId) => c.list('/fld/buildings/$buildingId/lineages');
  Future<Json> timeline(String defectId) => c.obj('/fld/defects/$defectId/lineage');
  Future<Json> candidates(String defectId) => c.obj('/fld/defects/$defectId/lineage/candidates');

  Future<Json> link(String defectId, String prevDefectId, String succession, {num? matchScore}) async =>
      asJson(await c.post('/fld/defects/$defectId/lineage', {
        'prevDefectId': prevDefectId,
        'succession': succession,
        'matchScore': ?matchScore,
      }));

  Future<Json> unlink(String defectId, String reason) async =>
      asJson(await c.post('/fld/defects/$defectId/lineage:unlink', {'reason': reason}));

  /// 이번 회차에서 이전 결함의 승계 상태(다음 결함 없음 — REPAIRED · DISAPPEARED · INACCESSIBLE, V0077)
  Future<Json> carry(String roundId, String prevDefectId, String status, {String? reason}) async =>
      asJson(await c.post('/fld/rounds/$roundId/lineage/carry', {
        'prevDefectId': prevDefectId,
        'status': status,
        'reason': ?reason,
      }));

  Future<Json> clearCarry(String roundId, String prevDefectId, String reason) async =>
      asJson(await c.post('/fld/rounds/$roundId/lineage/carry:clear', {'prevDefectId': prevDefectId, 'reason': reason}));
}
