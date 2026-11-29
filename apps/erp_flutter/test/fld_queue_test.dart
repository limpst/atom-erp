import 'dart:convert';

import 'package:erp_flutter/api/fld_api.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/features/fld/offline_queue.dart';
import 'package:flutter_test/flutter_test.dart';

import 'helpers.dart';

void main() {
  group('HLC', () {
    test('형식 wallMs16:counter4:node · 같은 ms 면 counter 증가', () {
      final c = HlcClock('dev-1', now: () => 1764400000000);
      final a = c.next(), b = c.next();
      expect(HlcClock.format.hasMatch(a), isTrue);
      expect(a, '0001764400000000:0000:dev-1');
      expect(b, '0001764400000000:0001:dev-1');
      expect(a.compareTo(b), lessThan(0));
    });
    test('observe 뒤에는 저장된 HLC 보다 늦다(시계가 뒤로 가도)', () {
      final c = HlcClock('d', now: () => 1000);
      c.observe(HlcClock.pack(5000, 3, 'd'));
      expect(c.next(), HlcClock.pack(5000, 4, 'd'));
    });
  });

  group('오프라인 큐', () {
    late MemoryStore store;
    late FakeServer server;
    late FldOfflineQueue q;
    var n = 0;

    setUp(() async {
      store = MemoryStore();
      server = FakeServer();
      n = 0;
      q = FldOfflineQueue(store: store, deviceId: '00000000-0000-4000-8000-00000000d001', clock: HlcClock('d1', now: () => 1764400000000), idGen: () => 'id-${n++}');
      await q.load();
    });

    test('결함 핀 1건 = DefectCreated + 측정값마다 DefectMeasured + 메모', () async {
      final defectId = await q.recordDefect(
        roundId: 'r1', zoneId: 'z1', typeCode: 'CRK', u: 0.25, v: 1.2,
        measures: {'width_mm': 0.3, 'length_m': 1.2}, units: fldMeasureUnitsForTest, memo: '외벽 수직 균열',
        at: DateTime.utc(2026, 11, 29, 1),
      );
      expect(q.entries.map((e) => e.op.eventType), ['DefectCreated', 'DefectMeasured', 'DefectMeasured', 'DefectAttributesSet']);
      expect(q.entries.every((e) => e.op.defectId == defectId), isTrue);
      final created = q.entries.first.op.payload;
      expect(created['geomNorm'], {'type': 'Point', 'coords': [0.25, 1.0]}); // v 는 0~1 로 자름
      expect(created['zoneId'], 'z1');
      final m = q.entries[1].op.payload;
      expect(m, {'item': 'width_mm', 'value': 0.3, 'unit': 'mm', 'method': 'VISUAL', 'measuredAt': '2026-11-29T01:00:00.000Z'});
      expect(q.pendingCount, 4);
      // 로컬 저장 확인: 새 큐로 다시 읽어도 남아 있다
      final q2 = FldOfflineQueue(store: store);
      await q2.load();
      expect(q2.entries.length, 4);
      expect(q2.deviceId, '00000000-0000-4000-8000-00000000d001');
    });

    test('동기화: 회차별 push 본문 · 결과로 상태 갱신', () async {
      await q.recordDefect(roundId: 'r1', zoneId: 'z1', typeCode: 'CRK', u: .5, v: .5, measures: {'width_mm': 0.3}, units: fldMeasureUnitsForTest);
      server.on('POST', '/api/v1/fld/sync/push', (req) {
        final b = jsonDecode(req.body) as Map<String, dynamic>;
        return {
          'batchId': 'b1',
          'results': [
            for (final o in b['ops'] as List)
              o['eventType'] == 'DefectMeasured'
                  ? {'opId': o['opId'], 'status': 'CONFLICT', 'conflictId': 'c1', 'message': '측정값 충돌'}
                  : {'opId': o['opId'], 'status': 'ACCEPTED', 'seq': 11},
          ],
        };
      });
      final out = await q.sync(FldApi(server.api()));
      final body = jsonDecode(server.requests.single.body) as Map<String, dynamic>;
      expect(body['deviceId'], '00000000-0000-4000-8000-00000000d001');
      expect(body['roundId'], 'r1');
      expect((body['ops'] as List).first.keys, containsAll(['opId', 'defectId', 'eventType', 'hlc', 'payload']));
      expect((body['ops'] as List).first.containsKey('status'), isFalse, reason: '로컬 상태는 보내지 않는다');
      expect(out.accepted, 1);
      expect(out.conflicts, 1);
      expect(q.entries.map((e) => e.op.status), ['ACCEPTED', 'CONFLICT']);
      expect(q.pendingCount, 0);
      await q.clearDone();
      expect(q.entries.single.op.status, 'CONFLICT');
    });

    test('오프라인이면 그대로 대기 · 다음 전송은 같은 opId', () async {
      await q.recordDefect(roundId: 'r1', zoneId: 'z1', typeCode: 'SPL', u: .1, v: .1, measures: {'area_m2': 0.4}, units: fldMeasureUnitsForTest);
      server.offline = true;
      final out = await q.sync(FldApi(server.api()));
      expect(out.offline, isTrue);
      expect(q.pendingCount, 2);
      final firstIds = q.entries.map((e) => e.op.opId).toList();
      server.offline = false;
      server.on('POST', '/api/v1/fld/sync/push', (req) => {
            'results': [for (final o in (jsonDecode(req.body)['ops'] as List)) {'opId': o['opId'], 'status': 'DUPLICATE'}]
          });
      await q.sync(FldApi(server.api()));
      final sent = (jsonDecode(server.requests.last.body)['ops'] as List).map((o) => o['opId']).toList();
      expect(sent, firstIds);
      expect(q.pendingCount, 0);
    });

    test('회차 캐시는 오프라인에서도 남는다', () async {
      await q.cacheRound({'id': 'r9', 'roundNo': 1, 'zones': [{'id': 'z9', 'zoneName': '1F-A'}]});
      final q2 = FldOfflineQueue(store: store);
      await q2.load();
      expect(q2.rounds['r9']!['zones'], isNotEmpty);
    });
  });

  test('PushRequest JSON', () {
    final r = PushRequest(deviceId: 'd', roundId: 'r', ops: [FldOp(opId: 'o', defectId: 'x', eventType: 'DefectRemoved', hlc: 'h', payload: {})]);
    expect(r.toJson(), {
      'deviceId': 'd', 'roundId': 'r', 'clientLastPulledSeq': 0,
      'ops': [{'opId': 'o', 'defectId': 'x', 'eventType': 'DefectRemoved', 'hlc': 'h', 'payload': {}}],
    });
  });

  test('충돌 해결 선택지: REMOVE_WINS 는 서버 값만', () {
    expect(FldApi.allowedResolutions({'strategy': 'REMOVE_WINS'}), ['KEEP_SERVER']);
    expect(FldApi.allowedResolutions({'strategy': 'MANUAL'}), hasLength(3));
  });
}

const fldMeasureUnitsForTest = {'width_mm': 'mm', 'length_m': 'm', 'area_m2': 'm2'};
