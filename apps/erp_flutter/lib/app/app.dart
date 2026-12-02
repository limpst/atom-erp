import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import '../api/config.dart';
import '../api/erp_api.dart';
import '../api/http_client.dart';
import '../auth/auth_state.dart';
import '../features/fld/offline_queue.dart';
import '../features/ptl/portal_pages.dart';
import 'nav.dart';
import 'router.dart';
import 'shell.dart';
import 'storage.dart';
import 'theme.dart';

/// 앱 전체 의존성 — main 과 widget test 가 같은 방식으로 만든다
class AppDeps {
  AppDeps({required this.api, required this.auth, required this.theme, required this.fldQueue});
  final ErpApi api;
  final AuthState auth;
  final ThemeController theme;
  final FldOfflineQueue fldQueue;

  static AppDeps create({KeyValueStore? store, ApiClient? client, AuthMode? mode}) {
    final s = store ?? PrefsStore();
    final auth = AuthState(mode: mode ?? configuredAuthMode, store: s);
    final c = client ?? ApiClient(baseUrl: resolveApiBase());
    c.headerProvider = auth.headers;
    return AppDeps(api: ErpApi(c), auth: auth, theme: ThemeController(s), fldQueue: FldOfflineQueue(store: s));
  }

  Future<void> init() async {
    await Future.wait([auth.init(), theme.load(), fldQueue.load()]);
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
        ],
        child: Consumer2<ThemeController, AuthState>(
          builder: (context, t, auth, _) => MaterialApp(
            title: '에이톰 ERP',
            debugShowCheckedModeBanner: false,
            theme: buildTheme(Brightness.light),
            darkTheme: buildTheme(Brightness.dark),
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
    if (!auth.ready) return const Scaffold(body: Center(child: Text('인증 확인 중…')));
    if (auth.session == null) {
      return Scaffold(
        body: Center(
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            Text(auth.mode == AuthMode.oidc ? 'Keycloak(OIDC) 로그인이 필요합니다.' : '사용자를 선택하세요(dev 헤더 인증).'),
            if (auth.error != null) Text(auth.error!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
            const SizedBox(height: 12),
            if (auth.mode == AuthMode.oidc)
              FilledButton(onPressed: auth.login, child: const Text('로그인'))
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
      if (!customer) return AppShell(path: '/', child: const Center(child: Text('고객 포털은 고객(CUSTOMER) 계정 전용입니다')));
      return PortalShell(path: r.path, child: r.def!.builder(r.args));
    }
    return Title(
      title: pageTitleFor(r.path), // 브라우저 탭 · 화면 낭독기 제목(WCAG 2.4.2)
      color: Theme.of(context).colorScheme.primary,
      child: AppShell(
        path: r.path,
        child: r.def == null ? const Center(child: Text('페이지를 찾을 수 없습니다')) : r.def!.builder(r.args),
      ),
    );
  }
}

/// 화면 제목 = 경로와 가장 길게 맞는 메뉴 이름 + " — 에이톰 ERP" (상세 화면은 목록 메뉴 이름)
String pageTitleFor(String path) {
  NavItem? best;
  for (final g in nav) {
    for (final i in g.items) {
      final p = i.path;
      if (p == null) continue;
      final hit = p == '/' ? path == '/' : (path == p || path.startsWith('$p/'));
      if (hit && (best == null || p.length > best.path!.length)) best = i;
    }
  }
  return best == null ? '에이톰 ERP' : '${best.label} — 에이톰 ERP';
}
