import 'package:material_ui/material_ui.dart';

import 'fonts.dart';
import 'storage.dart';

const _seed = Color(0xFF1F5FAD);

/// [languageCode] 가 vi 이면 Noto Sans 를 먼저 쓴다(Noto Sans KR 에 베트남어 글자가 없다). 나머지는 Noto Sans KR + Noto Sans 보충.
ThemeData buildTheme(Brightness b, {String? languageCode}) {
  final scheme = ColorScheme.fromSeed(seedColor: _seed, brightness: b);
  final latinFirst = languageCode == 'vi';
  return ThemeData(
    colorScheme: scheme,
    fontFamily: latinFirst ? kLatinFontFamily : kAppFontFamily, // 앱 내장 Noto Sans KR(web 이 글꼴을 인터넷에서 받지 않게, 2026-12-03)
    fontFamilyFallback: [latinFirst ? kAppFontFamily : kLatinFontFamily], // 없는 글자는 다른 내장 글꼴에서(인터넷에서 받지 않음)
    useMaterial3: true,
    // 접근성(WCAG 2.2 · docs/ACCESSIBILITY_WCAG.md): compact 는 버튼 터치 대상을 40dp 로 줄인다.
    // 터치 기기(Android · iOS · 그 브라우저)는 standard(48dp), 마우스 데스크톱만 compact(≥ 24px, 2.5.8 충족).
    visualDensity: VisualDensity.adaptivePlatformDensity,
    materialTapTargetSize: MaterialTapTargetSize.padded,
    // focus 표시(2.4.7): 기본 12 % 회색 대신 primary 24 % — 밝은/어두운 테마 모두 눈에 띈다
    focusColor: scheme.primary.withValues(alpha: 0.24),
    scaffoldBackgroundColor: b == Brightness.light ? const Color(0xFFF6F7F9) : const Color(0xFF14161A),
    inputDecorationTheme: const InputDecorationTheme(border: OutlineInputBorder()),
    cardTheme: const CardThemeData(margin: EdgeInsets.zero),
    dataTableTheme: DataTableThemeData(headingRowColor: WidgetStatePropertyAll(scheme.surfaceContainerHighest)),
  );
}

/// light / dark 전환(사용자 기기에 기억)
class ThemeController extends ChangeNotifier {
  ThemeController(this.store);
  final KeyValueStore store;
  static const key = 'atom-erp.theme';
  ThemeMode mode = ThemeMode.light;

  Future<void> load() async {
    final v = await store.read(key);
    mode = v == 'dark' ? ThemeMode.dark : ThemeMode.light;
    notifyListeners();
  }

  Future<void> toggle() async {
    mode = mode == ThemeMode.dark ? ThemeMode.light : ThemeMode.dark;
    notifyListeners();
    await store.write(key, mode == ThemeMode.dark ? 'dark' : 'light');
  }
}
