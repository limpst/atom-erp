import 'dart:ui' as ui;

import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import '../api/config.dart';
import '../api/erp_api.dart';
import '../api/http_client.dart';
import '../auth/auth_state.dart';
import '../features/fld/offline_queue.dart';
import '../features/ptl/portal_pages.dart';
import '../l10n/l10n.dart';
import 'locale_state.dart';
import 'nav.dart';
import 'router.dart';
import 'shell.dart';
import 'storage.dart';
import 'theme.dart';

/// 앱 전체 의존성 — main 과 widget test 가 같은 방식으로 만든다
class AppDeps {
  AppDeps({required this.api, required this.auth, required this.theme, required this.fldQueue, LocaleState? locale})
      : locale = locale ?? LocaleState(MemoryStore());
  final ErpApi api;
  final AuthState auth;
  final ThemeController theme;
  final FldOfflineQueue fldQueue;

  /// 화면 언어(ko · en · vi) — 기기 로컬 저장, 서버 저장 없음
  final LocaleState locale;

  /// [deviceLocales] 가 없으면: 실제 앱(store 를 주지 않음)은 기기 언어, 시험(store 주입)은 비움 → ko 로 시작.
  static AppDeps create({KeyValueStore? store, ApiClient? client, AuthMode? mode, List<Locale>? deviceLocales}) {
    final s = store ?? PrefsStore();
    final auth = AuthState(mode: mode ?? configuredAuthMode, store: s);
    final c = client ?? ApiClient(baseUrl: resolveApiBase());
    c.headerProvider = auth.headers;
    final device = deviceLocales ?? (store == null ? ui.PlatformDispatcher.instance.locales : const <Locale>[]);
    return AppDeps(
      api: ErpApi(c),
      auth: auth,
      theme: ThemeController(s),
      fldQueue: FldOfflineQueue(store: s),
      locale: LocaleState(s, deviceLocales: device),
    );
  }

  Future<void> init() async {
    await Future.wait([auth.init(), theme.load(), fldQueue.load(), locale.load()]);
  }
}

class ErpApp extends StatelessWidget {
  const ErpApp({super.key, required this.deps, this.initialRoute});
  final AppDeps deps;
  final String? initialRoute;

  @override
  Widget build(BuildContext context) => MultiProvider(
        providers: [
          Provider<ErpApi>.value(value: deps.api),
          ChangeNotifierProvider<AuthState>.value(value: deps.auth),
          ChangeNotifierProvider<ThemeController>.value(value: deps.theme),
          ChangeNotifierProvider<FldOfflineQueue>.value(value: deps.fldQueue),
          ChangeNotifierProvider<LocaleState>.value(value: deps.locale),
        ],
        child: Consumer3<ThemeController, AuthState, LocaleState>(
          builder: (context, t, auth, ls, _) => MaterialApp(
            onGenerateTitle: (c) => c.l10n.appTitle,
            debugShowCheckedModeBanner: false,
            // 화면 언어: LocaleState 가 정한 값(저장된 선택 → 기기 언어 → ko). docs/I18N.md
            locale: ls.locale,
            supportedLocales: appSupportedLocales,
            localizationsDelegates: appLocalizationsDelegates,
            theme: buildTheme(Brightness.light, languageCode: ls.languageCode),
            darkTheme: buildTheme(Brightness.dark, languageCode: ls.languageCode),
            themeMode: t.mode,
            initialRoute: initialRoute,
            onGenerateInitialRoutes: (name) => [_route(RouteSettings(name: name))],
            onGenerateRoute: _route,
          ),
        ),
      );

  static Route<dynamic> _route(RouteSettings s) => PageRouteBuilder(
        settings: s,
        transitionDuration: Duration.zero,
        reverseTransitionDuration: Duration.zero,
        pageBuilder: (context, _, _) => RouteGate(name: s.name ?? '/'),
      );
}

/// 인증 확인 · 고객/직원 화면 분리 · 경로 → 화면
class RouteGate extends StatelessWidget {
  const RouteGate({super.key, required this.name});
  final String name;

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthState>();
    final tr = context.l10n;
    if (!auth.ready) return Scaffold(body: Center(child: Text(tr.authChecking)));
    if (auth.session == null) {
      return Scaffold(
        // 로그인 전에도 언어를 고를 수 있게(오른쪽 위)
        appBar: AppBar(title: Text(tr.appTitle), actions: const [LocaleMenu(), SizedBox(width: 8)]),
        body: Center(
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            Text(auth.mode == AuthMode.oidc ? tr.loginOidcRequired : tr.loginPickDevUser),
            if (auth.error != null) Text(auth.error!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
            const SizedBox(height: 12),
            if (auth.mode == AuthMode.oidc)
              FilledButton(onPressed: auth.login, child: Text(tr.loginButton))
            else
              const UserPicker(),
          ]),
        ),
      );
    }
    final r = resolveRoute(name);
    final customer = auth.session!.isCustomer;
    // 고객 포털 사용자는 내부 화면 대신 /portal (서버도 내부 API 를 403 으로 막는다)
    if (customer && !(r.def?.portal ?? false)) return const PortalShell(path: '/portal', child: PortalHomePage());
    if (r.def?.portal ?? false) {
      if (!customer) return AppShell(path: '/', child: Center(child: Text(tr.portalCustomerOnly)));
      return PortalShell(path: r.path, child: r.def!.builder(r.args));
    }
    return Title(
      title: pageTitleFor(r.path, tr), // 브라우저 탭 · 화면 낭독기 제목(WCAG 2.4.2)
      color: Theme.of(context).colorScheme.primary,
      child: AppShell(
        path: r.path,
        child: r.def == null ? Center(child: Text(tr.pageNotFound)) : r.def!.builder(r.args),
      ),
    );
  }
}

/// 화면 제목 = 경로와 가장 길게 맞는 메뉴 이름 + " — 에이톰 ERP" (상세 화면은 목록 메뉴 이름). [t] 가 없으면 ko.
String pageTitleFor(String path, [AppLocalizations? t]) {
  final tr = t ?? koStrings;
  NavItem? best;
  for (final g in nav) {
    for (final i in g.items) {
      final p = i.path;
      if (p == null) continue;
      final hit = p == '/' ? path == '/' : (path == p || path.startsWith('$p/'));
      if (hit && (best == null || p.length > best.path!.length)) best = i;
    }
  }
  return best == null ? tr.appTitle : tr.pageTitleWithMenu(navItemLabel(tr, best));
}
