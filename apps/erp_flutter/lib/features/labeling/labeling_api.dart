import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart';
import '../../widgets/common.dart';

/// 균열 라벨링 직무 API(서버 V0068 · /api/v1/aip/label-tasks · /label-queue).
/// module_apis.dart 는 공유 파일이라 이 화면 전용 client 를 여기에 둔다.
class LabelingApi {
  LabelingApi(this.c);
  final ApiClient c;

  // 라벨러(LABELER)
  Future<Json> mine() => c.obj('/aip/label-tasks/mine');

  /// 다음 과제 — 없으면 null(서버 204)
  Future<Json?> claimNext() async {
    final r = await c.post('/aip/label-tasks:claim-next', {});
    return r is Map ? asJson(r) : null;
  }

  Future<Json> task(String id) => c.obj('/aip/label-tasks/$id');
  Future<Uint8List> image(String id) async {
    final r = await c.request('GET', '/aip/label-tasks/$id/image', accept: 'image/*, application/problem+json', asBytes: true);
    return r.bytes ?? Uint8List(0);
  }

  Future<Json> submit(String id, Json body) async => asJson(await c.post('/aip/label-tasks/$id/submission', body));
  Future<Json> release(String id) async => asJson(await c.post('/aip/label-tasks/$id/release', {}));

  // 검수자(QA · SYSADMIN)
  Future<List<Json>> queue({String? status}) => c.list('/aip/label-queue', {'status': status});
  Future<Json> consensus(String id) => c.obj('/aip/label-queue/$id');
  Future<Json> assign(String id, String labelerId, {bool dual = false}) async =>
      asJson(await c.post('/aip/label-queue/$id/assignments', {'labelerId': labelerId, if (dual) 'dual': true}));
  Future<Json> review(String id, bool approved, {String? submissionId, String? card}) async =>
      asJson(await c.post('/aip/label-queue/$id/review', {'approved': approved, 'submissionId': submissionId, 'feedbackCard': card}));
}

extension LabelingApiCtx on BuildContext {
  LabelingApi get labeling => LabelingApi(api.client);
}
