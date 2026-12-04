import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import '../auth/auth_state.dart';
import '../l10n/l10n.dart';

/// 역할이 없으면 화면 대신 안내 문구(erp-web RoleGate 와 같음). 서버도 같은 역할로 막는다 — 화면은 안내만 한다.
class RoleGate extends StatelessWidget {
  const RoleGate({super.key, required this.roles, required this.child, this.what});
  final List<String> roles;
  final Widget child;

  /// 안내 문구의 대상. 없으면 "이 화면"(현재 언어).
  final String? what;

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthState>();
    if (auth.hasRole(roles)) return child;
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Text(context.l10n.roleGateDenied(what ?? context.l10n.roleGateThisScreen, roles.join(' · ')), key: const ValueKey('role-gate-denied')),
      ),
    );
  }
}

/// 4-eyes · SoD: 내가 만든(올린) 항목이면 사유 문구, 아니면 null
String? selfApprovalBlock(String me, Iterable<Object?> authors, String reason) =>
    me.isNotEmpty && authors.any((a) => a != null && '$a' == me) ? reason : null;
