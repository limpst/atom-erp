import 'dart:convert';
import 'dart:typed_data';

import 'package:crypto/crypto.dart';
import 'package:erp_flutter/api/fld_api.dart';
import 'package:erp_flutter/api/i18n_fx_api.dart';
import 'package:erp_flutter/api/tus_client.dart';
import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/drone/drone_api.dart';
import 'package:erp_flutter/features/drone/drone_logic.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'helpers.dart';

/// 묶음 L(2026-12-03): 외화환산손익 평가 화면 · 드론 영상 이어 올리기(공용 tus 클라이언트) · 비행 로그 CSV/DAT — 합성 데이터만
DevUser _user(String name) => devUsers.firstWhere((u) => u.name == name);

http.Response _json(Object data, {int status = 200, Map<String, String> headers = const {}}) =>
    http.Response.bytes(utf8.encode(jsonEncode(data)), status, headers: {'content-type': 'application/json; charset=utf-8', ...headers});

Future<FakeServer> _pump(WidgetTester t, DevUser u, void Function(FakeServer s) setup) async {
  t.view.physicalSize = const Size(1400, 2400);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final s = FakeServer();
  s.json('GET', '/api/v1/core/projects', [
    {'id': 'p1', 'projectNo': 'PRJ-2032-0001', 'name': '(합성) 해외 진단', 'status': 'ACTIVE', 'serviceType': 'PRECISE_DIAG', 'version': 0},
  ]);
  setup(s);
  final st = MemoryStore()..data[AuthState.devKey] = jsonEncode(Session.fromDev(u).toJson());
  final deps = AppDeps.create(store: st, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(deps: deps, initialRoute: '/cst/fx-rates'));
  await t.pumpAndSettle();
  return s;
}

const _reval = {
  'id': 'r1', 'projectId': 'p1', 'projectNo': 'PRJ-2032-0001', 'currency': 'EUR', 'valuationDate': '2032-01-31',
  'contractAmountOrig': 100000.00, 'contractAmountKrw': 130000000, 'valuationFxRate': 1350, 'valuationRateDate': '2032-01-30',
  'differenceKrw': 5000000, 'deltaKrw': 5000000, 'trigger': 'MANUAL',
};

void main() {
  group('외화환산손익', () {
    test('평가 결과 요약 · 상태 이름', () {
      expect(
          revaluationSummary({
            'valuationDate': '2032-01-31',
            'results': [
              {'status': 'POSTED'},
              {'status': 'UNCHANGED'},
              {'status': 'SKIPPED_NO_RATE'},
              {'status': 'POSTED'},
            ],
          }),
          '평가일 2032-01-31 — 기록 2 · 이미 평가 1 · 건너뜀 1');
      expect(revaluationStatusLabel['SKIPPED_EARLIER'], contains('건너뜀'));
    });

    test('API: 실행 POST /cst/fx-revaluations:run · 전체 · 프로젝트 기록', () async {
      final s = FakeServer();
      s.json('POST', '/api/v1/cst/fx-revaluations:run', {'valuationDate': '2032-01-31', 'results': []});
      final api = CstFxApi(s.api());
      await api.runRevaluation({'valuationDate': '2032-01-31', 'projectId': 'p1'});
      expect(jsonDecode(s.calls('POST', '/api/v1/cst/fx-revaluations:run').single.body), {'valuationDate': '2032-01-31', 'projectId': 'p1'});
      await api.revaluations(currency: 'EUR');
      expect(s.calls('GET', '/api/v1/cst/fx-revaluations').single.url.queryParameters['currency'], 'EUR');
      await api.projectRevaluations('p1');
      expect(s.calls('GET', '/api/v1/cst/projects/p1/fx-revaluations'), hasLength(1));
    });

    testWidgets('재무: 평가 기록 표 · 평가 실행(평가일) → POST, 결과 요약', (t) async {
      final s = await _pump(t, _user('윤재무'), (s) {
        s.json('GET', '/api/v1/cst/fx-revaluations', [_reval]);
        s.json('POST', '/api/v1/cst/fx-revaluations:run', {
          'valuationDate': '2032-01-31',
          'results': [
            {'projectId': 'p1', 'status': 'POSTED', 'revaluation': _reval},
          ],
        });
      });
      expect(find.byKey(const ValueKey('fx-revaluations')), findsOneWidget);
      expect(find.text('5,000,000 KRW'), findsWidgets);
      expect(find.text('1350 (2032-01-30)'), findsOneWidget);
      await t.ensureVisible(find.byKey(const ValueKey('fx-reval-run')));
      await t.tap(find.byKey(const ValueKey('fx-reval-run')));
      await t.pumpAndSettle();
      await t.tap(find.text('평가'));
      await t.pumpAndSettle();
      final body = jsonDecode(s.calls('POST', '/api/v1/cst/fx-revaluations:run').single.body) as Map<String, dynamic>;
      expect(body['valuationDate'], isNotEmpty);
      expect(body.containsKey('currency'), isFalse, reason: '통화를 비우면 전체');
      expect(find.textContaining('기록 1'), findsOneWidget);
    });

    testWidgets('PM: 실행 버튼 없음 · 전체 기록이 아니라 고른 프로젝트 기록만 읽는다', (t) async {
      final s = await _pump(t, _user('최책임'), (s) {
        s.json('GET', '/api/v1/cst/projects/p1/fx-revaluations', [_reval]);
      });
      expect(find.byKey(const ValueKey('fx-reval-run')), findsNothing);
      expect(find.byKey(const ValueKey('fx-revaluations')), findsOneWidget);
      expect(s.calls('GET', '/api/v1/cst/projects/p1/fx-revaluations'), isNotEmpty);
      expect(s.calls('GET', '/api/v1/cst/fx-revaluations'), isEmpty);
    });
  });

  group('이어 올리기(tus 공용)', () {
    test('TusClient: HEAD Upload-Offset · PATCH 머리(Tus-Resumable · Upload-Offset · sha256 체크섬) — FLD 와 같은 모양', () async {
      final s = FakeServer();
      s.on('HEAD', '/api/v1/aip/uploads/u1', (_) => http.Response('', 200, headers: {'upload-offset': '1000', 'tus-resumable': '1.0.0'}));
      s.json('PATCH', '/api/v1/aip/uploads/u1', {'uploadId': 'u1', 'offset': 1003, 'length': 2000});
      final t = TusClient(s.api(), '/aip/uploads');
      expect(await t.offset('u1'), 1000);
      final chunk = Uint8List.fromList([1, 2, 3]);
      final r = await t.patch('u1', 1000, chunk);
      expect(r['offset'], 1003);
      final p = s.calls('PATCH', '/api/v1/aip/uploads/u1').single;
      expect(p.headers['Upload-Offset'], '1000');
      expect(p.headers['Tus-Resumable'], kTusVersion);
      expect(p.headers['Upload-Checksum'], 'sha256 ${base64.encode(sha256.convert(chunk).bytes)}');
      expect(p.headers['Content-Type'], startsWith('application/offset+octet-stream'));
      expect(p.bodyBytes, chunk);
      // FLD 도 같은 클라이언트(경로만 다름)
      expect(FldApi(s.api()).tus.basePath, '/fld/uploads');
      expect(maxChunkOf({'fld-max-chunk-bytes': '5'}), 5);
      expect(maxChunkOf({'upload-max-chunk-bytes': '7', 'fld-max-chunk-bytes': '5'}), 7);
    });

    test('드론 영상: 큰 파일 = 세션 → PATCH 청크(서버 상한에 맞춤) · offset 불일치면 서버 offset 부터 · 끝나면 영상 뷰', () async {
      final s = FakeServer();
      final bytes = Uint8List.fromList(List.generate(25, (i) => i));
      s.json('POST', '/api/v1/aip/drone-videos', {'id': 'v9', 'status': 'UPLOADING'});
      s.on('POST', '/api/v1/aip/drone-videos/v9/uploads',
          (_) => _json({'uploadId': 'u9', 'videoId': 'v9', 'offset': 0, 'length': 25, 'status': 'OPEN'}, status: 201, headers: {'upload-max-chunk-bytes': '10'}));
      var server = 0;
      var conflictOnce = true;
      s.on('PATCH', '/api/v1/aip/uploads/u9', (r) {
        final off = int.parse(r.headers['Upload-Offset']!);
        if (off == 10 && conflictOnce) {
          // 앞 응답이 유실돼 서버는 이미 20 까지 받았다고 가정 — 409 + currentOffset
          conflictOnce = false;
          server = 20;
          return _json({'status': 409, 'code': 'AIP-409-004', 'currentOffset': 20}, status: 409);
        }
        server = off + r.bodyBytes.length;
        return _json({'uploadId': 'u9', 'offset': server, 'length': 25, 'status': server == 25 ? 'COMPLETED' : 'OPEN'});
      });
      s.json('GET', '/api/v1/aip/drone-videos/v9', {'id': 'v9', 'status': 'STORED'});
      final sent = <int>[];
      final v = await DroneApi(s.api()).uploadVideo(
          projectId: 'p1', fileName: 'DJI_0002.MP4', bytes: bytes, directPutMaxBytes: 8, chunkBytes: 16, onProgress: (a, _) => sent.add(a));
      expect(v['status'], 'STORED');
      expect(s.calls('PUT', '/api/v1/aip/drone-videos/v9/content'), isEmpty, reason: '큰 파일은 한 번 PUT 을 쓰지 않는다');
      final offsets = [for (final c in s.calls('PATCH', '/api/v1/aip/uploads/u9')) c.headers['Upload-Offset']];
      expect(offsets, ['0', '10', '20'], reason: '서버 상한 10 바이트 청크, 409 뒤 서버 offset 20 부터(10~19 재전송 없음)');
      expect(s.calls('PATCH', '/api/v1/aip/uploads/u9').last.bodyBytes, bytes.sublist(20));
      expect(sent.last, 25);
    });

    test('비행 로그 MIME: CSV · DAT 추가, 웹 파일 선택도 허용', () {
      expect(logMimeOf('FLY001.CSV'), 'text/csv');
      expect(logMimeOf('FLY001.DAT'), 'application/octet-stream');
      expect(logMimeOf('log.pdf'), 'application/pdf');
      expect(flightLogAccept, contains('.dat'));
    });
  });
}
