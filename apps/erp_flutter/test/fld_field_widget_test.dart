import 'dart:convert';
import 'dart:typed_data';

import 'package:erp_flutter/api/erp_api.dart';
import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/app/theme.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/fld/blob_store.dart';
import 'package:erp_flutter/features/fld/fld_field_page.dart';
import 'package:erp_flutter/features/fld/offline_queue.dart';
import 'package:erp_flutter/features/fld/photo_picker.dart';
import 'package:erp_flutter/features/fld/sheet_view.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import 'fld_photo_pull_test.dart' show TusFake, fakeJpeg;
import 'helpers.dart';

/// 1×1 PNG(합성)
final _png1x1 = base64.decode('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==');

void main() {
  testWidgets('현장 화면: 도면 그림 위 핀(확대 · 이동 가능) → 결함 사진(갤러리) → 동기화 = push · 사진 업로드 · pull(다른 기기 핀)', (t) async {
    t.view.physicalSize = const Size(1280, 2600);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final store = MemoryStore();
    store.data[AuthState.devKey] = jsonEncode(Session.fromDev(devUsers[4]).toJson());
    store.data[FldOfflineQueue.kRounds] = jsonEncode({
      'r1': {
        'id': 'r1',
        'roundNo': 1,
        'surveyType': 'PRECISE_INSPECTION',
        'zones': [
          {
            'id': 'z1',
            'zoneName': '1F-도면',
            'status': 'IN_PROGRESS',
            'sheet': {'sheetId': 's1', 'title': '(합성) 1층 평면도', 'versionNo': 1, 'widthPx': 200, 'heightPx': 100, 'sha256': 'abc', 'imagePath': '/api/v1/fac/drawings/s1/image'}
          }
        ]
      }
    });
    final blobs = MemoryBlobStore()..data['sheet-s1-abc'] = Uint8List.fromList(_png1x1);
    final s = FakeServer();
    final deps = AppDeps.create(store: store, client: s.api(), mode: AuthMode.dev);
    deps.fldQueue.blobStore = blobs;
    await deps.init();
    final photo = fakeJpeg(2500, 9);
    var picks = 0;
    Future<PickedPhoto?> picker({required bool camera}) async {
      picks++;
      expect(camera, isFalse);
      return PickedPhoto('IMG_0009.jpg', photo);
    }

    await t.pumpWidget(MultiProvider(
      providers: [
        Provider<ErpApi>.value(value: deps.api),
        ChangeNotifierProvider<AuthState>.value(value: deps.auth),
        ChangeNotifierProvider<FldOfflineQueue>.value(value: deps.fldQueue),
      ],
      child: MaterialApp(theme: buildTheme(Brightness.light), home: Scaffold(body: FldFieldPage(photoPicker: picker))),
    ));
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('round-r1')));
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('zone-z1')));
    await t.pumpAndSettle();

    // 격자가 아니라 기기에 저장된 도면 그림 · 그림 비율(200×100 = 2:1)
    expect(find.byType(InteractiveViewer), findsOneWidget);
    expect(find.descendant(of: find.byType(SheetView), matching: find.byType(Image)), findsOneWidget);
    final area = t.getSize(find.byKey(const ValueKey('fld-sheet')));
    expect(area.width / area.height, closeTo(2.0, 0.01));

    // 확대해도 누른 점은 그림 기준 좌표: 2배 확대 뒤 화면 가운데 = 그림 가운데(0.5, 0.5)
    await t.tap(find.byKey(const ValueKey('sheet-zoom-in')));
    await t.pumpAndSettle();
    expect(find.textContaining('150%'), findsOneWidget);
    await t.tapAt(t.getCenter(find.byType(InteractiveViewer)));
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('form-submit')));
    await t.pumpAndSettle();
    final created = deps.fldQueue.entries.single.op;
    final coords = (created.payload['geomNorm'] as Map)['coords'] as List;
    expect((coords[0] as num).toDouble(), closeTo(0.5, 0.01));
    expect((coords[1] as num).toDouble(), closeTo(0.5, 0.01));
    expect(created.payload['sheetId'], 's1', reason: '핀 좌표의 기준 도면 시트');
    expect(created.payload['sheetVersion'], 1);

    // 결함 행의 갤러리 버튼 → 사진 기기 저장 + PhotoAttached
    final gallery = find.byKey(ValueKey('photo-gallery-${created.defectId}'));
    await t.ensureVisible(gallery);
    await t.tap(gallery);
    await t.pumpAndSettle();
    expect(picks, 1);
    expect(deps.fldQueue.photos.single.sizeBytes, 2500);
    expect(deps.fldQueue.entries.map((e) => e.op.eventType), ['DefectCreated', 'PhotoAttached']);

    // 동기화: push → tus 업로드 → pull(다른 기기 결함 1건)
    s.on('POST', '/api/v1/fld/sync/push', (req) {
      final ops = (jsonDecode(req.body) as Map<String, dynamic>)['ops'] as List;
      var seq = 1;
      return {
        'results': [for (final o in ops) {'opId': o['opId'], 'status': 'ACCEPTED', 'seq': seq++}]
      };
    });
    TusFake(s).install();
    s.json('GET', '/api/v1/fld/sync/pull', {
      'events': [
        {
          'seq': 7,
          'opId': 'o7',
          'defectId': 'other-1',
          'eventType': 'DefectCreated',
          'hlc': '0001764400000100:0000:B',
          'deviceId': 'dev-B',
          'payload': {
            'zoneId': 'z1',
            'typeCode': 'SPL',
            'geomNorm': {'type': 'Point', 'coords': [0.8, 0.2]},
            '_server': {'code': 'SPL-0001'}
          }
        }
      ],
      'lastSeq': 7,
      'changeToken': 'tok-7',
      'hasMore': false,
    });
    await t.tap(find.byKey(const ValueKey('fld-sync')));
    await t.pumpAndSettle();
    expect(deps.fldQueue.photos.single.status, 'VERIFIED');
    expect(find.text('VERIFIED'), findsOneWidget);
    expect(find.text('SPL-0001'), findsOneWidget, reason: '다른 기기 결함이 이 구역 결함 표에');
    expect(find.textContaining('서버 반영(다른 기기'), findsOneWidget);
    expect(find.textContaining('받음 1'), findsWidgets);
    expect(s.calls('GET', '/api/v1/fld/sync/pull').single.url.queryParameters['deviceId'], deps.fldQueue.deviceId);
  });
}
