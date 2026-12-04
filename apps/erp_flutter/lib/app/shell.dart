import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import '../api/erp_api.dart';
import '../api/labels.dart';
import '../auth/auth_state.dart';
import '../auth/dev_users.dart';
import '../features/inbox/inbox_page.dart';
import '../l10n/l10n.dart';
import '../widgets/a11y.dart';
import '../widgets/common.dart';
import 'breakpoints.dart';
import 'locale_state.dart';
import 'nav.dart';
import 'theme.dart';

// 폭 기준은 breakpoints.dart 한 곳에서 정한다(840dp). 이 파일을 import 하던 화면(고객 포털 등)이 그대로 쓰게 다시 내보낸다
export 'breakpoints.dart' show kWideBreakpoint, isWideWidth;

/// 내부 직원 화면 틀: 폭 ≥ [kWideBreakpoint](840dp) 이면 사이드 메뉴, 좁으면 drawer
class AppShell extends StatelessWidget {
  const AppShell({super.key, required this.path, required this.child});
  final String path;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthState>();
    final groups = navFor(auth.hasRole);
    return LayoutBuilder(builder: (context, c) {
      final wide = isWideWidth(c.maxWidth);
      final menu = SideNav(groups: groups, current: path, inDrawer: !wide);
      if (wide) {
        // 첫 Tab = "본문으로 건너뛰기"(2.4.1) — 메뉴 30여 항목을 지나지 않고 본문으로.
        // 넓은 틀은 AppBar 가 없어 태블릿(edge-to-edge)에서 상태 표시줄 밑으로 그려졌다 — SafeArea 로 비켜 둔다
        // (Android 점검 2026-12-04 결함 C. 좁은 분기는 AppBar 가, 고객 포털 넓은 틀은 같은 SafeArea 가 처리한다)
        return Scaffold(
          body: SafeArea(
            key: const ValueKey('shell-wide-safe'),
            child: SkipLinkFrame(
              builder: (content) => Row(children: [
                SizedBox(width: 260, child: Material(elevation: 1, child: menu)),
                Expanded(
                  child: Column(children: [
                    const TopBar(),
                    const Divider(height: 1),
                    Expanded(child: content(child)),
                  ]),
                ),
              ]),
            ),
          ),
        );
      }
      return Scaffold(
        appBar: AppBar(title: Text(context.l10n.appTitle), actions: const [InboxBadge(), LocaleMenu(), ThemeToggle()]),
        drawer: Drawer(child: SafeArea(child: menu)),
        body: Column(children: [
          const Padding(padding: EdgeInsets.symmetric(horizontal: 8, vertical: 4), child: UserPicker()),
          const Divider(height: 1),
          Expanded(child: child),
        ]),
      );
    });
  }
}

class SideNav extends StatelessWidget {
  const SideNav({super.key, required this.groups, required this.current, this.inDrawer = false});
  final List<NavGroup> groups;
  final String current;
  final bool inDrawer;

  bool _active(String p) => p == '/' ? current == '/' : (current == p || (current.startsWith('$p/') && !_longerMatch(p)));
  bool _longerMatch(String p) =>
      groups.expand((g) => g.items).any((i) => i.path != null && i.path != p && i.path!.startsWith(p) && current.startsWith(i.path!));

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return ListView(
      key: const ValueKey('side-nav'),
      padding: const EdgeInsets.symmetric(vertical: 8),
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 8),
          child: Text(t.appTitle, style: Theme.of(context).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.bold)),
        ),
        for (final g in groups)
          if (g.items.isNotEmpty) ...[
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 4),
              // 메뉴 묶음 제목: outline(그래픽용 3:1) 대신 onSurfaceVariant — 글자 대비 4.5:1(1.4.3) · 화면 낭독기 머리글(1.3.1)
              child: Semantics(
                header: true,
                child: Text(navGroupLabel(t, g), style: Theme.of(context).textTheme.labelSmall?.copyWith(color: Theme.of(context).colorScheme.onSurfaceVariant)),
              ),
            ),
            for (final i in g.items)
              ListTile(
                dense: true,
                enabled: i.path != null,
                selected: i.path != null && _active(i.path!),
                title: Text(navItemLabel(t, i)),
                trailing: Text(i.module, style: Theme.of(context).textTheme.labelSmall),
                onTap: i.path == null
                    ? null
                    : () {
                        if (inDrawer) Navigator.of(context).pop();
                        Navigator.of(context).pushNamedAndRemoveUntil(i.path!, (r) => false);
                      },
              ),
          ],
      ],
    );
  }
}

class TopBar extends StatelessWidget {
  const TopBar({super.key});
  @override
  Widget build(BuildContext context) => const Padding(
        padding: EdgeInsets.symmetric(horizontal: 12, vertical: 6),
        // 기준 840dp 에서 본문 폭 580dp — 사용자 선택(280dp)이 줄어들 수 있게 Flexible, 오른쪽 정렬은 Spacer 대신 end
        child: Row(mainAxisAlignment: MainAxisAlignment.end, children: [
          InboxBadge(), SizedBox(width: 8), Flexible(child: UserPicker()), SizedBox(width: 8), LocaleMenu(), ThemeToggle(),
        ]),
      );
}

/// 상단 사용자 선택(dev: 헤더 인증) · OIDC 로그아웃. 고객(CUSTOMER)으로 바꾸면 /portal, 직원으로 바꾸면 / 로 간다.
class UserPicker extends StatelessWidget {
  const UserPicker({super.key});
  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthState>();
    final t = context.l10n;
    final s = auth.session;
    if (auth.mode == AuthMode.oidc) {
      return Row(mainAxisSize: MainAxisSize.min, children: [
        Text(s?.name ?? ''),
        const SizedBox(width: 6),
        Text(s?.roles.map((r) => lbl(authRoleLabels, r)).join(' · ') ?? '', style: Theme.of(context).textTheme.bodySmall),
        TextButton(onPressed: auth.logout, child: Text(t.logoutButton)),
      ]);
    }
    return Row(mainAxisSize: MainAxisSize.min, children: [
      Tooltip(
        message: t.devAuthTooltip,
        child: StatusBadge(t.devAuthBadge, tone: Tone.warn),
      ),
      const SizedBox(width: 8),
      Flexible(
        child: SizedBox(
          width: 280,
          child: DropdownButton<String>(
          key: const ValueKey('dev-user-picker'),
          value: devUsers.any((u) => u.id == s?.actorId) ? s?.actorId : null,
          isDense: false, // 터치 대상 48dp(2.5.8) — isDense 는 24dp
          isExpanded: true,
          hint: Text(t.userPickerHint),
          items: [for (final u in devUsers) DropdownMenuItem(value: u.id, child: Text('${u.name} (${u.roles.join(',')})', overflow: TextOverflow.ellipsis))],
          onChanged: (id) => switchUser(context, devUsers.firstWhere((u) => u.id == id)),
          ),
        ),
      ),
    ]);
  }

  static Future<void> switchUser(BuildContext context, DevUser u) async {
    final api = context.read<ErpApi>();
    final auth = context.read<AuthState>();
    final nav = Navigator.of(context);
    final messenger = ScaffoldMessenger.maybeOf(context);
    final t = context.l10n;
    String? clientOrgId;
    if (u.clientName != null) {
      try {
        clientOrgId = await api.core.resolveClientOrgId(u.clientName!, adminActorId: devUserId(9));
      } catch (_) {}
      if (clientOrgId == null) messenger?.showSnackBar(SnackBar(content: Text(t.clientOrgNotFound(u.clientName!))));
    }
    api.client.etags.clear();
    await auth.switchDevUser(Session.fromDev(u, clientOrgId: clientOrgId));
    nav.pushNamedAndRemoveUntil(u.roles.contains('CUSTOMER') ? '/portal' : '/', (r) => false);
  }
}

class ThemeToggle extends StatelessWidget {
  const ThemeToggle({super.key});
  @override
  Widget build(BuildContext context) {
    final t = context.watch<ThemeController>();
    return IconButton(
      key: const ValueKey('theme-toggle'),
      tooltip: context.l10n.themeToggle,
      icon: Icon(t.mode == ThemeMode.dark ? Icons.light_mode : Icons.dark_mode),
      onPressed: t.toggle,
    );
  }
}
