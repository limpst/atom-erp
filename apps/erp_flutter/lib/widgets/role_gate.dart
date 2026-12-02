import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import '../auth/auth_state.dart';

/// 역할이 없으면 화면 대신 안내 문구(erp-web RoleGate 와 같음). 서버도 같은 역할로 막는다 — 화면은 안내만 한다.
class RoleGate extends StatelessWidget {
  const RoleGate({super.key, required this.roles, required this.child, this.what = '이 화면'});
  final List<String> roles;
  final Widget child;
  final String what;

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthState>();
    if (auth.hasRole(roles)) return child;
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Text('$what은(는) ${roles.join(' · ')} 역할만 볼 수 있습니다', key: const ValueKey('role-gate-denied')),
      ),
    );
  }
}

/// 4-eyes · SoD: 내가 만든(올린) 항목이면 사유 문구, 아니면 null
String? selfApprovalBlock(String me, Iterable<Object?> authors, String reason) =>
    me.isNotEmpty && authors.any((a) => a != null && '$a' == me) ? reason : null;
