import 'package:flutter_web_plugins/url_strategy.dart';
import 'package:material_ui/material_ui.dart';

import 'app/app.dart';
import 'app/fonts.dart';

Future<void> main() async {
  // web: 주소를 /projects/… 형식(# 없음)으로 — 서버는 모르는 경로에 index.html 을 돌려줘야 한다(SPA fallback)
  usePathUrlStrategy();
  WidgetsFlutterBinding.ensureInitialized();
  registerFontLicenses();
  final deps = AppDeps.create();
  await deps.init();
  runApp(ErpApp(deps: deps));
}
