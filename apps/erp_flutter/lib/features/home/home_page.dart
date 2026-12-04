import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import '../../api/labels.dart';
import '../../auth/auth_state.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';

List<(String, String, String)> _screens(AppLocalizations t) => [
      ('/projects', t.homeCardProjects, t.homeCardProjectsDesc),
      ('/sal/estimates', t.homeCardEstimates, t.homeCardEstimatesDesc),
      ('/hrq/timesheets', t.homeCardTimesheets, t.homeCardTimesheetsDesc),
      ('/fcd/cases', t.homeCardFcdCases, t.homeCardFcdCasesDesc),
      ('/reports', t.homeCardReports, t.homeCardReportsDesc),
      ('/fld/field', t.homeCardFldField, t.homeCardFldFieldDesc),
    ];

class HomePage extends StatelessWidget {
  const HomePage({super.key});
  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthState>();
    final s = auth.session;
    final t = context.l10n;
    return PageScaffold(title: t.navHome, children: [
      Section(
        title: t.homeCurrentUser,
        child: Wrap(spacing: 12, crossAxisAlignment: WrapCrossAlignment.center, children: [
          Text(s?.name ?? '—', style: const TextStyle(fontWeight: FontWeight.bold)),
          Text(s?.roles.map((r) => '$r ${lbl(authRoleLabels, r)}').join(' · ') ?? ''),
          StatusBadge(auth.mode == AuthMode.dev ? 'dev header auth' : 'OIDC', tone: Tone.info),
        ]),
      ),
      Wrap(spacing: 12, runSpacing: 12, children: [
        for (final (path, title, desc) in _screens(t))
          SizedBox(
            width: 320,
            child: Card(
              child: ListTile(
                title: Text(title, style: TextStyle(color: Theme.of(context).colorScheme.primary)),
                subtitle: Text(desc),
                onTap: () => context.go(path),
              ),
            ),
          ),
      ]),
      const SizedBox(height: 16),
      Text(t.homeSyntheticNotice),
    ]);
  }
}
