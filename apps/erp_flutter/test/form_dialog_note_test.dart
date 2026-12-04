import 'package:erp_flutter/l10n/l10n.dart';
import 'package:erp_flutter/widgets/common.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

/// Android 점검(2026-12-04): 입력 대화상자 안내문(note) 바로 아래 outlined 칸의 떠 있는 라벨이 안내문과 겹쳤다.
/// 안내문 아래 간격이 라벨이 칸 위로 올라오는 높이보다 커야 한다(간격 없을 때 8px · 고친 뒤 24px, 시험 글꼴 기준).
void main() {
  testWidgets('입력 대화상자: 안내문과 첫 칸 라벨이 겹치지 않는다(휴대폰 폭 411dp)', (t) async {
    t.view.physicalSize = const Size(411, 900);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    late BuildContext ctx;
    await t.pumpWidget(MaterialApp(
      locale: const Locale('ko'),
      supportedLocales: appSupportedLocales,
      localizationsDelegates: appLocalizationsDelegates,
      home: Scaffold(body: Builder(builder: (c) {
        ctx = c;
        return const SizedBox();
      })),
    ));
    formDialog(ctx, '결함 기록', const [
      FSpec('typeCode', '결함 유형', kind: FKind.select, options: {'CRK': 'Crack'}, initial: 'CRK'),
      FSpec('width_mm', '균열폭 width_mm (mm)', kind: FKind.number),
    ], note: '통신이 없어도 저장됩니다. 연결되면 서버로 보냅니다.');
    await t.pumpAndSettle();

    final note = t.getRect(find.text('통신이 없어도 저장됩니다. 연결되면 서버로 보냅니다.'));
    final label = t.getRect(find.text('결함 유형'));
    expect(find.byKey(const ValueKey('form-note')), findsOneWidget);
    // 시험 글꼴은 기기 글꼴보다 줄 높이가 작아 0 간격에서도 8px 가 남는다 — 기기 한글 글꼴에서 겹침을 막는 여유 12px 이상을 본다
    expect(label.top - note.bottom, greaterThanOrEqualTo(12), reason: 'note $note · label $label');
  });
}
