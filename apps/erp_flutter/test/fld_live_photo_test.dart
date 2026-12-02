import 'dart:io';

import 'package:erp_flutter/api/erp_api.dart';
import 'package:erp_flutter/api/fac_drawing_api.dart';
import 'package:erp_flutter/api/http_client.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/fld/blob_store.dart';
import 'package:erp_flutter/features/fld/offline_queue.dart';
import 'package:flutter_test/flutter_test.dart';

import 'fld_photo_pull_test.dart' show fakeJpeg;

/// 실제 dev 서버(합성 시드 DevSeedDrawing — 구역 "1F-도면") 연동: 도면 그림 받기 → 핀 → 사진 tus 업로드(작은 청크) → 다른 기기 pull.
/// 평소에는 건너뛴다. 실행: ERP_LIVE_BASE=http://127.0.0.1:8093 flutter test test/fld_live_photo_test.dart
void main() {
  final base = Platform.environment['ERP_LIVE_BASE'];
  ErpApi as(String userId, List<String> roles) =>
      ErpApi(ApiClient(baseUrl: base ?? '', headers: () => {'X-Actor-Id': userId, 'X-Roles': roles.join(',')}));

  test('live: 도면 그림 · 사진 이어 올리기 · pull', skip: base == null ? 'ERP_LIVE_BASE 없음' : null, () async {
    final admin = as(devUserId(9), ['ADMIN']);
    final pm = as(devUserId(4), ['PM']);
    Json? round;
    Json? zone;
    for (final p in await admin.core.projects()) {
      try {
        for (final r in await pm.fld.rounds(p.id)) {
          final z = asList(r['zones']).where((z) => z['zoneName'] == '1F-도면').firstOrNull;
          if (z != null) {
            round = r;
            zone = z;
          }
        }
      } on ProblemError {
        continue;
      }
      if (zone != null) break;
    }
    expect(zone, isNotNull, reason: 'dev 시드 구역 1F-도면');
    final z = zone!;
    final sheet = asJson(z['sheet']);
    stdout.writeln('sheet ${sheet['title']} v${sheet['versionNo']} ${sheet['widthPx']}x${sheet['heightPx']}');
    final eng = devUsers.firstWhere((x) => x.id == '${z['assigneeId']}');
    final api = as(eng.id, eng.roles);

    final q = FldOfflineQueue(store: MemoryStore(), blobStore: MemoryBlobStore(), chunkBytes: 64 * 1024);
    await q.load();
    expect(await q.cacheRound(round!, drawings: FacDrawingApi(api.client)), 1);
    final img = await q.sheetImage(z);
    stdout.writeln('도면 그림 ${img?.length} B');
    expect(img, isNotNull);

    final defect = await q.recordDefect(
        roundId: '${round['id']}', zoneId: '${z['id']}', typeCode: 'CRK', u: 0.31, v: 0.62,
        measures: {'width_mm': 0.25, 'length_m': 0.9}, units: {'width_mm': 'mm', 'length_m': 'm'},
        sheetId: '${sheet['sheetId']}', sheetVersion: (sheet['versionNo'] as num).toInt());
    final photo = await q.addPhoto(roundId: '${round['id']}', defectId: defect, bytes: fakeJpeg(200 * 1024, DateTime.now().millisecond), name: 'live.jpg');
    final out = await q.syncAll(api.fld);
    stdout.writeln('syncAll: $out');
    expect(q.photos.single.status, 'VERIFIED', reason: q.photos.single.message);
    final verify = await pm.fld.verify(photo.photoId);
    stdout.writeln('verify: ${verify['result']}');
    expect(verify['result'], 'MATCH');

    // 다른 기기(PM)가 pull 로 이 결함을 받는다
    final other = FldOfflineQueue(store: MemoryStore(), blobStore: MemoryBlobStore());
    await other.load();
    await Future<void>.delayed(const Duration(seconds: 3)); // 서버 가시성 지연 창(2초)
    final got = await other.pull(pm.fld, '${round['id']}');
    final d = other.pulls['${round['id']}']!.defects[defect];
    stdout.writeln('pull: $got events · 받은 결함 ${d?.code} ${d?.uv} 사진 ${d?.photos.length}');
    expect(d, isNotNull);
    expect(d!.uv, (0.31, 0.62));
    expect(d.photos, contains(photo.photoId));
  });
}
