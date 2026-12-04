import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import '../l10n/l10n.dart';
import 'storage.dart';

/// 화면 언어(ko · en · vi) — 사용자가 고른 값은 기기 로컬(KeyValueStore = SharedPreferences · web localStorage)에 둔다.
/// 서버에는 저장하지 않는다(마이그레이션 없음). 서버 보고서 언어(RPT ko · en · vi · ru)와는 별개다.
///
/// 처음 값: 저장된 선택 → 기기 언어(지원 언어 중 첫 일치) → ko.
class LocaleState extends ChangeNotifier {
  LocaleState(this.store, {this.deviceLocales = const []});

  static const key = 'atom-erp.locale';

  final KeyValueStore store;

  /// 기기 언어 목록(선호 순). 시험은 비워 두어 ko 로 시작한다.
  final List<Locale> deviceLocales;

  Locale locale = fallbackLocale;

  /// 사용자가 메뉴에서 고른 적이 있는가(저장된 값이 있는가)
  bool chosen = false;

  String get languageCode => locale.languageCode;

  Future<void> load() async {
    String? saved;
    try {
      saved = await store.read(key);
    } catch (_) {}
    final s = supportedOrNull(saved);
    chosen = s != null;
    locale = s ?? resolveDeviceLocale(deviceLocales);
    AppLocale.set(locale); // BuildContext 없는 코드 라벨 · 형식 함수용 전역 값(묶음 R, docs/I18N.md)
    notifyListeners();
  }

  /// 메뉴에서 고름 → 바로 화면 반영, 기기에 저장
  Future<void> select(Locale l) async {
    final s = supportedOrNull(l.languageCode);
    if (s == null) return;
    locale = s;
    AppLocale.set(s); // 코드 라벨 · 형식 함수 언어도 같이(묶음 R)
    chosen = true;
    notifyListeners();
    try {
      await store.write(key, s.languageCode);
    } catch (_) {}
  }
}

/// 지원 언어면 그 Locale(언어 코드만), 아니면 null
Locale? supportedOrNull(String? languageCode) {
  if (languageCode == null) return null;
  for (final l in appSupportedLocales) {
    if (l.languageCode == languageCode.toLowerCase()) return l;
  }
  return null;
}

/// 기기 언어 목록에서 지원 언어 중 첫 일치(ko-KR → ko, vi-VN → vi), 없으면 ko
Locale resolveDeviceLocale(List<Locale> device) {
  for (final d in device) {
    final s = supportedOrNull(d.languageCode);
    if (s != null) return s;
  }
  return fallbackLocale;
}

/// 앱 바 언어 메뉴(KO · EN · VI). 고르면 [LocaleState] 에 저장한다.
class LocaleMenu extends StatelessWidget {
  const LocaleMenu({super.key});

  static String codeLabel(Locale l) => l.languageCode.toUpperCase();

  static String nativeName(AppLocalizations t, Locale l) => switch (l.languageCode) {
        'en' => t.languageEn,
        'vi' => t.languageVi,
        _ => t.languageKo,
      };

  @override
  Widget build(BuildContext context) {
    final ls = context.watch<LocaleState>();
    final t = context.l10n;
    return PopupMenuButton<Locale>(
      key: const ValueKey('locale-menu'),
      tooltip: t.languageMenu,
      initialValue: ls.locale,
      onSelected: ls.select,
      itemBuilder: (_) => [
        for (final l in appSupportedLocales)
          CheckedPopupMenuItem<Locale>(
            key: ValueKey('locale-${l.languageCode}'),
            value: l,
            checked: l == ls.locale,
            child: Text('${codeLabel(l)}  ${nativeName(t, l)}'),
          ),
      ],
      // 터치 대상 48dp(2.5.8) · 글자로 현재 언어를 보여 준다(아이콘만이면 뜻을 모른다)
      child: ConstrainedBox(
        constraints: const BoxConstraints(minHeight: 48, minWidth: 48),
        child: Row(mainAxisSize: MainAxisSize.min, children: [
          const Icon(Icons.translate, size: 20),
          const SizedBox(width: 4),
          Text(codeLabel(ls.locale), key: const ValueKey('locale-current')),
        ]),
      ),
    );
  }
}
