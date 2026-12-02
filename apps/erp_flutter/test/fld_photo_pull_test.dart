import 'dart:convert';
import 'dart:typed_data';

import 'package:crypto/crypto.dart';
import 'package:erp_flutter/api/fac_drawing_api.dart';
import 'package:erp_flutter/api/fld_api.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/features/fld/blob_store.dart';
import 'package:erp_flutter/features/fld/fld_projection.dart';
import 'package:erp_flutter/features/fld/offline_queue.dart';
import 'package:erp_flutter/features/fld/photo_queue.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;

import 'helpers.dart';

/// 합성 JPEG 처럼 보이는 바이트(앞 3바이트 = JPEG 서명) — 크기 n, 내용은 seed 로 다르게
Uint8List fakeJpeg(int n, [int seed = 1]) {
  final b = Uint8List(n);
  for (var i = 0; i < n; i++) {
    b[i] = (i * 31 + seed * 7) & 0xFF;
  }
  b[0] = 0xFF;
  b[1] = 0xD8;
  b[2] = 0xFF;
  return b;
}

/// 서버 tus 이어 올리기 대역 — FldController /uploads 와 같은 규칙(offset 일치 · 체크섬 · 마지막 청크에서 SHA-256 비교)
class TusFake {
  TusFake(this.server, {this.maxChunk = 5 * 1024 * 1024});
  final FakeServer server;
  final int maxChunk;
  final received = BytesBuilder();
  String? sha;
  int length = 0;
  int patches = 0;

  /// 이 PATCH 번호(1부터)에서 네트워크가 끊긴 것처럼 던진다
  int? dropAt;
  bool corruptHash = false;
  final offsetsSent = <int>[];

  void install() {
    server.on('POST', '/api/v1/fld/uploads', (req) {
      final b = jsonDecode(req.body) as Map<String, dynamic>;
      sha = b['sha256'] as String;
      length = (b['sizeBytes'] as num).toInt();
      return http.Response(
          jsonEncode({'uploadId': 'u1', 'photoId': b['photoId'], 'offset': received.length, 'length': length, 'status': 'OPEN', 'photoState': 'UPLOADING'}),
          received.isEmpty ? 201 : 200,
          headers: {'content-type': 'application/json', 'fld-max-chunk-bytes': '$maxChunk', 'tus-resumable': '1.0.0'});
    });
    server.on('HEAD', '/api/v1/fld/uploads/u1', (req) => http.Response('', 200, headers: {'upload-offset': '${received.length}', 'upload-length': '$length'}));
    server.on('PATCH', '/api/v1/fld/uploads/u1', (req) {
      patches++;
      if (dropAt != null && patches == dropAt) throw http.ClientException('끊김');
      final offset = int.parse(req.headers['Upload-Offset']!);
      offsetsSent.add(offset);
      expect(req.headers['Tus-Resumable'], '1.0.0');
      expect(req.headers['Content-Type'], startsWith('application/offset+octet-stream'));
      final chunk = req.bodyBytes;
      expect(req.headers['Upload-Checksum'], 'sha256 ${base64.encode(sha256.convert(chunk).bytes)}');
      if (offset != received.length) {
        return problem(409, 'FLD-409-002', 'offset 불일치').withExtra({'currentOffset': received.length});
      }
      received.add(chunk);
      final done = received.length == length;
      if (done) {
        final ok = !corruptHash && sha256.convert(received.toBytes()).toString() == sha;
        if (!ok) {
          return problem(409, 'FLD-409-004', '서버 재계산 SHA-256 이 기기 해시와 다릅니다').withExtra({'reupload': true});
        }
      }
      return http.Response(
          jsonEncode({'uploadId': 'u1', 'offset': received.length, 'length': length, 'status': done ? 'COMPLETED' : 'OPEN', 'photoState': done ? 'VERIFIED' : 'UPLOADING'}),
          200,
          headers: {'content-type': 'application/json'});
    });
  }
}

extension on http.Response {
  http.Response withExtra(Map<String, Object?> extra) {
    final j = {...jsonDecode(body) as Map<String, dynamic>, ...extra};
    return http.Response.bytes(utf8.encode(jsonEncode(j)), statusCode, headers: headers);
  }
}

void main() {
  late MemoryStore store;
  late MemoryBlobStore blobs;
  late FakeServer server;
  late FldOfflineQueue q;
  var n = 0;

  setUp(() async {
    store = MemoryStore();
    blobs = MemoryBlobStore();
    server = FakeServer();
    n = 0;
    q = FldOfflineQueue(
        store: store,
        deviceId: '00000000-0000-4000-8000-00000000d001',
        clock: HlcClock('d1', now: () => 1764400000000),
        idGen: () => 'id-${n++}',
        blobStore: blobs,
        chunkBytes: 1000);
    await q.load();
  });

  void acceptAllPushes() => server.on('POST', '/api/v1/fld/sync/push', (req) {
        final ops = (jsonDecode(req.body) as Map<String, dynamic>)['ops'] as List;
        var seq = 10;
        return {
          'results': [for (final o in ops) {'opId': o['opId'], 'status': 'ACCEPTED', 'seq': seq++}]
        };
      });

  group('사진 형식 판별', () {
    test('JPEG · PNG · WebP · HEIC 서명, 그 밖은 null', () {
      expect(sniffImageMime(fakeJpeg(10)), 'image/jpeg');
      expect(sniffImageMime(Uint8List.fromList([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0])), 'image/png');
      expect(sniffImageMime(Uint8List.fromList([...'RIFF'.codeUnits, 0, 0, 0, 0, ...'WEBP'.codeUnits])), 'image/webp');
      expect(sniffImageMime(Uint8List.fromList([0, 0, 0, 0x18, ...'ftyp'.codeUnits, ...'heic'.codeUnits])), 'image/heic');
      expect(sniffImageMime(Uint8List.fromList(utf8.encode('%PDF-1.7'))), isNull);
    });
  });

  group('사진 추가', () {
    test('원본은 BlobStore, 결함 연결은 PhotoAttached op(sha256 · 크기), 업로드 대기열 1장', () async {
      final defect = await q.recordDefect(roundId: 'r1', zoneId: 'z1', typeCode: 'CRK', u: .5, v: .5);
      final img = fakeJpeg(3500);
      final p = await q.addPhoto(roundId: 'r1', defectId: defect, bytes: img, name: 'IMG_0001.jpg');
      expect(p.sha256, sha256.convert(img).toString());
      expect(p.mimeType, 'image/jpeg');
      expect(blobs.data[p.blobKey], img);
      final op = q.entries.last.op;
      expect(op.eventType, 'PhotoAttached');
      expect(op.defectId, defect);
      expect(op.payload, containsPair('photoId', p.photoId));
      expect(op.payload, containsPair('sha256', p.sha256));
      expect(op.payload, containsPair('sizeBytes', 3500));
      expect(q.photoWaitingCount, 1);
      // 다시 읽어도 남는다(앱 재시작)
      final q2 = FldOfflineQueue(store: store, blobStore: blobs);
      await q2.load();
      expect(q2.photos.single.photoId, p.photoId);
    });

    test('같은 사진 두 번 · 사진이 아닌 파일은 거부', () async {
      final img = fakeJpeg(100);
      await q.addPhoto(roundId: 'r1', defectId: 'd1', bytes: img);
      expect(() => q.addPhoto(roundId: 'r1', defectId: 'd1', bytes: img), throwsArgumentError);
      expect(() => q.addPhoto(roundId: 'r1', defectId: 'd1', bytes: Uint8List.fromList(utf8.encode('<html>'))), throwsArgumentError);
    });
  });

  group('사진 이어 올리기(tus)', () {
    test('push 뒤 청크(1000 B)로 올림 · 서버 청크 상한과 작은 쪽 · 체크섬 · 마지막에 VERIFIED', () async {
      acceptAllPushes();
      final tus = TusFake(server, maxChunk: 800)..install();
      final defect = await q.recordDefect(roundId: 'r1', zoneId: 'z1', typeCode: 'CRK', u: .5, v: .5);
      final img = fakeJpeg(3500);
      await q.addPhoto(roundId: 'r1', defectId: defect, bytes: img);
      final out = await q.sync(FldApi(server.api()));
      expect(out.photosVerified, 1);
      expect(q.photos.single.status, 'VERIFIED');
      expect(tus.received.toBytes(), img);
      expect(tus.offsetsSent, [0, 800, 1600, 2400, 3200]); // 서버 상한 800 < 앱 1000
      // push 가 업로드보다 먼저(결함 · 사진 행이 서버에 먼저 있어야 한다)
      final order = server.requests.map((r) => '${r.method} ${r.url.path}').toList();
      expect(order.indexOf('POST /api/v1/fld/sync/push'), lessThan(order.indexOf('POST /api/v1/fld/uploads')));
      final create = jsonDecode(server.calls('POST', '/api/v1/fld/uploads').single.body) as Map<String, dynamic>;
      expect(create, containsPair('defectId', defect));
      expect(create, containsPair('mimeType', 'image/jpeg'));
      expect(create, containsPair('sizeBytes', 3500));
    });

    test('2번째 청크에서 끊김 → 대기(offset 1000 저장) → 다음 동기화는 HEAD offset 부터: 이미 보낸 바이트 재전송 0', () async {
      acceptAllPushes();
      final tus = TusFake(server)
        ..dropAt = 2
        ..install();
      final defect = await q.recordDefect(roundId: 'r1', zoneId: 'z1', typeCode: 'CRK', u: .5, v: .5);
      final img = fakeJpeg(3500, 2);
      await q.addPhoto(roundId: 'r1', defectId: defect, bytes: img);
      final first = await q.sync(FldApi(server.api()));
      expect(first.offline, isTrue);
      expect(q.photos.single.status, 'UPLOADING');
      expect(q.photos.single.offset, 1000);
      expect(q.photos.single.uploadId, 'u1');
      // 앱 재시작 뒤에도 같은 세션 · offset
      final q2 = FldOfflineQueue(store: store, blobStore: blobs, chunkBytes: 1000);
      await q2.load();
      expect(q2.photos.single.offset, 1000);
      tus.dropAt = null;
      final second = await q2.sync(FldApi(server.api()));
      expect(second.photosVerified, 1);
      expect(server.calls('HEAD', '/api/v1/fld/uploads/u1'), hasLength(1));
      expect(server.calls('POST', '/api/v1/fld/uploads'), hasLength(1), reason: '세션은 하나');
      expect(tus.offsetsSent, [0, 1000, 2000, 3000]);
      final sentBytes = server.calls('PATCH', '/api/v1/fld/uploads/u1').fold<int>(0, (s, r) => s + r.bodyBytes.length);
      expect(sentBytes - 1000, img.length, reason: '끊긴 청크(1000 B) 1번만 다시 보냄 — 서버가 받은 바이트는 재전송 없음');
      expect(tus.received.toBytes(), img);
    });

    test('offset 불일치 409 → 서버 currentOffset 으로 맞춰 계속', () async {
      acceptAllPushes();
      final tus = TusFake(server)..install();
      final defect = await q.recordDefect(roundId: 'r1', zoneId: 'z1', typeCode: 'CRK', u: .5, v: .5);
      final img = fakeJpeg(2500, 3);
      final p = await q.addPhoto(roundId: 'r1', defectId: defect, bytes: img);
      // 서버는 이미 1000 B 를 받았는데 기기는 0 이라고 알고 있는 상황(다른 탭에서 보냄)
      tus.received.add(img.sublist(0, 1000));
      tus.length = img.length;
      tus.sha = p.sha256;
      p
        ..uploadId = 'u1'
        ..offset = 0
        ..status = 'UPLOADING';
      server.on('HEAD', '/api/v1/fld/uploads/u1', (req) => http.Response('', 200, headers: {'upload-offset': '0'})); // 낡은 값
      await q.sync(FldApi(server.api()));
      expect(q.photos.single.status, 'VERIFIED');
      expect(tus.offsetsSent, [0, 1000, 2000]);
      expect(tus.received.toBytes(), img);
    });

    test('서버 해시 불일치 → REJECTED, pull 의 reuploadRequests 로 다시 대기 → 재업로드 VERIFIED', () async {
      acceptAllPushes();
      final tus = TusFake(server)
        ..corruptHash = true
        ..install();
      final defect = await q.recordDefect(roundId: 'r1', zoneId: 'z1', typeCode: 'CRK', u: .5, v: .5);
      final p = await q.addPhoto(roundId: 'r1', defectId: defect, bytes: fakeJpeg(1500, 4));
      final out = await q.sync(FldApi(server.api()));
      expect(out.photosRejected, 1);
      expect(q.photos.single.status, 'REJECTED');
      expect(q.photos.single.message, contains('FLD-409-004'));
      server.json('GET', '/api/v1/fld/sync/pull', {
        'events': [],
        'lastSeq': 13,
        'changeToken': 't13',
        'hasMore': false,
        'reuploadRequests': [
          {'photoId': p.photoId, 'sha256': p.sha256, 'reason': 'HASH_MISMATCH', 'rejectCount': 1}
        ],
      });
      await q.pull(FldApi(server.api()), 'r1');
      expect(q.photos.single.status, 'QUEUED');
      tus
        ..corruptHash = false
        ..received.clear();
      final again = await q.sync(FldApi(server.api()));
      expect(again.photosVerified, 1);
    });

    test('PhotoAttached op 가 아직 전송 대기(오프라인)면 사진은 올리지 않는다', () async {
      final defect = await q.recordDefect(roundId: 'r1', zoneId: 'z1', typeCode: 'CRK', u: .5, v: .5);
      await q.addPhoto(roundId: 'r1', defectId: defect, bytes: fakeJpeg(500));
      server.offline = true;
      final out = await q.sync(FldApi(server.api()));
      expect(out.offline, isTrue);
      expect(server.requests.where((r) => r.url.path.contains('/uploads')), isEmpty);
      expect(q.photos.single.status, 'QUEUED');
    });
  });

  group('pull(다른 기기 변경 받기)', () {
    Map<String, dynamic> ev(int seq, String defect, String type, String hlc, Map<String, dynamic> payload, {String device = 'dev-B'}) =>
        {'seq': seq, 'opId': 'op-$seq', 'defectId': defect, 'eventType': type, 'hlc': hlc, 'deviceId': device, 'payload': payload};

    test('change token 커서 · hasMore 이어 받기 · 서버 규칙(LWW · 삭제 우선)으로 결함 상태 · 다음 push 의 clientLastPulledSeq', () async {
      var page = 0;
      server.on('GET', '/api/v1/fld/sync/pull', (req) {
        page++;
        if (page == 1) {
          expect(req.url.queryParameters['changeToken'], isNull);
          expect(req.url.queryParameters['deviceId'], q.deviceId);
          return {
            'events': [
              ev(1, 'dA', 'DefectCreated', '0001764400000100:0000:B', {
                'zoneId': 'z1',
                'typeCode': 'CRK',
                'geomNorm': {'type': 'Point', 'coords': [0.2, 0.3]},
                '_server': {'code': 'CRK-0001'}
              }),
              ev(2, 'dA', 'DefectMeasured', '0001764400000300:0000:B', {'item': 'width_mm', 'value': 0.4}),
            ],
            'lastSeq': 2,
            'changeToken': 'tok-2',
            'hasMore': true,
          };
        }
        expect(req.url.queryParameters['changeToken'], 'tok-2');
        return {
          'events': [
            // 늦게 도착한 옛 측정값(HLC 가 더 작음) — 이기지 못한다
            ev(3, 'dA', 'DefectMeasured', '0001764400000200:0000:C', {'item': 'width_mm', 'value': 0.1}, device: 'dev-C'),
            ev(4, 'dB', 'DefectCreated', '0001764400000400:0000:B', {
              'zoneId': 'z1',
              'typeCode': 'SPL',
              'geomNorm': {
                'type': 'LineString',
                'coords': [
                  [0.6, 0.7],
                  [0.65, 0.72]
                ]
              }
            }),
            ev(5, 'dB', 'DefectRemoved', '0001764400000100:0000:C', {'reason': '중복'}, device: 'dev-C'), // HLC 가 작아도 삭제는 이긴다
          ],
          'lastSeq': 5,
          'changeToken': 'tok-5',
          'hasMore': false,
          'pendingVisibility': true,
          'conflicts': [
            {'id': 'c1'}
          ],
        };
      });
      final got = await q.pull(FldApi(server.api()), 'r1');
      expect(got, 5);
      final st = q.pulls['r1']!;
      expect(st.changeToken, 'tok-5');
      expect(st.lastSeq, 5);
      expect(st.pendingVisibility, isTrue);
      expect(st.openConflicts, 1);
      final a = st.defects['dA']!;
      expect(a.code, 'CRK-0001');
      expect(a.attrs['width_mm'], 0.4);
      expect(a.uv, (0.2, 0.3));
      expect(st.defects['dB']!.removed, isTrue);
      expect(st.visible('z1').map((d) => d.defectId), ['dA']);
      // 저장돼 앱 재시작 뒤에도 커서 유지
      final q2 = FldOfflineQueue(store: store, blobStore: blobs);
      await q2.load();
      expect(q2.pulls['r1']!.changeToken, 'tok-5');
      expect(q2.pulls['r1']!.defects['dA']!.attrs['width_mm'], 0.4);
      // 다음 push 는 받은 곳(seq 5)까지 본 상태로 보낸다
      acceptAllPushes();
      await q.recordDefect(roundId: 'r1', zoneId: 'z1', typeCode: 'CRK', u: .1, v: .1);
      await q.sync(FldApi(server.api()));
      expect(jsonDecode(server.calls('POST', '/api/v1/fld/sync/push').single.body)['clientLastPulledSeq'], 5);
    });

    test('내 기기에서 ACCEPTED 된 op 도 서버 기준 결함 상태에(이 기기 표시) — 반영된 항목을 지워도 핀이 남는다', () async {
      acceptAllPushes();
      final d = await q.recordDefect(roundId: 'r1', zoneId: 'z1', typeCode: 'CRK', u: .25, v: .75, measures: {'width_mm': 0.3}, units: const {'width_mm': 'mm'});
      await q.syncAll(FldApi(server.api()));
      await q.clearDone();
      expect(q.entries, isEmpty);
      final mine = q.pulls['r1']!.defects[d]!;
      expect(mine.mine, isTrue);
      expect(mine.uv, (0.25, 0.75));
      expect(mine.attrs['width_mm'], 0.3);
      expect(server.calls('GET', '/api/v1/fld/sync/pull'), hasLength(1), reason: 'syncAll = push → 사진 → pull');
    });

    test('RemoteDefect JSON 왕복', () {
      final d = RemoteDefect('x')
        ..apply({
          'seq': 3,
          'eventType': 'DefectCreated',
          'hlc': '0001764400000100:0000:B',
          'deviceId': 'B',
          'payload': {
            'zoneId': 'z',
            'typeCode': 'CRK',
            'geomNorm': {'type': 'Point', 'coords': [0.1, 0.9]}
          }
        });
      final back = RemoteDefect.fromJson(jsonDecode(jsonEncode(d.toJson())) as Map<String, dynamic>);
      expect(back.uv, (0.1, 0.9));
      expect(back.fieldHlc['geom'], '0001764400000100:0000:B');
      expect(back.lastSeq, 3);
    });
  });

  group('도면 시트 그림', () {
    test('회차 저장 때 구역 도면 그림을 받아 BlobStore 에 — 이미 있으면 다시 받지 않음, 없는 구역은 null(격자)', () async {
      final png = Uint8List.fromList([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3]);
      server.on('GET', '/api/v1/fac/drawings/s1/image', (req) => http.Response.bytes(png, 200,
          headers: {'content-type': 'image/png', 'etag': '"abc"', 'x-image-width': '1600', 'x-image-height': '1131', 'x-drawing-version': '1'}));
      final round = {
        'id': 'r1',
        'roundNo': 1,
        'zones': [
          {
            'id': 'z1',
            'zoneName': '1F-도면',
            'sheet': {'sheetId': 's1', 'sha256': 'abc', 'versionNo': 1, 'widthPx': 1600, 'heightPx': 1131, 'imagePath': '/api/v1/fac/drawings/s1/image'}
          },
          {'id': 'z2', 'zoneName': '2F'}
        ]
      };
      final api = FacDrawingApi(server.api());
      expect(await q.cacheRound(round, drawings: api), 1);
      expect(await q.sheetImage((round['zones'] as List).first as Map<String, dynamic>), png);
      expect(await q.sheetImage((round['zones'] as List).last as Map<String, dynamic>), isNull);
      await q.cacheRound(round, drawings: api);
      expect(server.calls('GET', '/api/v1/fac/drawings/s1/image'), hasLength(1));
      final img = await api.image('s1');
      expect((img.width, img.height, img.sha256, img.versionNo), (1600, 1131, 'abc', 1));
    });

    test('도면 올리기: multipart(file) + 제목 · 종류는 query(UTF-8)', () async {
      server.on('POST', '/api/v1/fac/buildings/b1/drawings', (req) => {'sheetId': 's9', 'title': req.url.queryParameters['title'], 'versionNo': 1});
      final r = await FacDrawingApi(server.api()).upload('b1', '1F.png', Uint8List.fromList([1, 2, 3]), title: '1층 평면도');
      expect(r['title'], '1층 평면도');
      final req = server.calls('POST', '/api/v1/fac/buildings/b1/drawings').single;
      expect(req.headers['Content-Type'], startsWith('multipart/form-data; boundary='));
      expect(req.url.queryParameters['drawingKind'], 'PLAN');
      expect(utf8.decode(req.bodyBytes, allowMalformed: true), contains('name="file"; filename="1F.png"'));
    });
  });
}
