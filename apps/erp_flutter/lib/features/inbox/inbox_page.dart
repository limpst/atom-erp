import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import '../../api/erp_api.dart';
import '../../api/models.dart';
import '../../auth/auth_state.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';

class InboxResult {
  InboxResult(this.items, this.errors);
  final List<InboxItem> items;
  final Map<String, Object> errors;
}

Future<InboxResult> loadInbox(ErpApi api, AuthState auth) async {
  final s = auth.session;
  if (s == null) return InboxResult(const [], const {});
  final items = <InboxItem>[];
  final errors = <String, Object>{};
  await Future.wait(inboxSourcesFor(s.roles).map((src) async {
    try {
      items.addAll(await safeInboxFetch(src, api, s.actorId, s.roles));
    } catch (e) {
      errors[src.label] = e;
    }
  }));
  items.sort((a, b) => (b.at ?? '').compareTo(a.at ?? ''));
  return InboxResult(items, errors);
}

/// 내 할 일 — 모든 모듈에서 "내가 승인할 일"을 한 곳에
class InboxPage extends StatefulWidget {
  const InboxPage({super.key});
  @override
  State<InboxPage> createState() => _InboxPageState();
}

class _InboxPageState extends State<InboxPage> {
  late Future<InboxResult> _f;
  @override
  void initState() {
    super.initState();
    _f = loadInbox(context.read<ErpApi>(), context.read<AuthState>());
  }

  @override
  Widget build(BuildContext context) {
    final roles = context.watch<AuthState>().session?.roles ?? const [];
    return FutureBuilder<InboxResult>(
      future: _f,
      builder: (context, snap) {
        final r = snap.data;
        return PageScaffold(
          title: '내 할 일 ${r == null ? '' : '(${r.items.length})'}',
          actions: [
            OutlinedButton.icon(
              onPressed: () => setState(() => _f = loadInbox(context.read<ErpApi>(), context.read<AuthState>())),
              icon: const Icon(Icons.refresh),
              label: const Text('새로 고침'),
            ),
          ],
          children: [
            Section(
              title: '출처',
              child: Wrap(spacing: 8, runSpacing: 4, children: [
                for (final s in inboxSourcesFor(roles))
                  StatusBadge('${s.module} · ${s.label}', tone: r?.errors.containsKey(s.label) ?? false ? Tone.danger : Tone.info),
              ]),
            ),
            if (snap.connectionState != ConnectionState.done)
              const Center(child: CircularProgressIndicator())
            else ...[
              for (final e in r!.errors.entries) ProblemBox(e.value),
              Section(
                title: '할 일 목록',
                child: DataTableView<InboxItem>(
                  rows: r.items,
                  empty: '할 일이 없습니다',
                  onTap: (i) => context.go(i.link),
                  columns: [
                    Col('모듈', (i) => i.module, cell: (i) => StatusBadge(i.module, tone: Tone.info)),
                    Col('종류', (i) => i.kind),
                    Col('내용', (i) => '${i.title}${i.detail == null ? '' : ' — ${i.detail}'}'),
                    Col('요청 시각', (i) => i.at, text: (i) => fmtDateTime(i.at)),
                  ],
                ),
              ),
            ],
          ],
        );
      },
    );
  }
}

/// 머리글 숫자 배지(내 할 일 수)
class InboxBadge extends StatefulWidget {
  const InboxBadge({super.key});
  @override
  State<InboxBadge> createState() => _InboxBadgeState();
}

class _InboxBadgeState extends State<InboxBadge> {
  Future<InboxResult>? _f;
  String? _for;

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthState>();
    final key = auth.session?.actorId;
    if (key != _for) {
      _for = key;
      _f = loadInbox(context.read<ErpApi>(), auth);
    }
    return FutureBuilder<InboxResult>(
      future: _f,
      builder: (context, s) => IconButton(
        key: const ValueKey('inbox-badge'),
        tooltip: '내 할 일',
        onPressed: () => context.go('/inbox'),
        icon: Badge(
          isLabelVisible: (s.data?.items.length ?? 0) > 0,
          label: Text('${s.data?.items.length ?? 0}'),
          child: const Icon(Icons.inbox_outlined),
        ),
      ),
    );
  }
}
