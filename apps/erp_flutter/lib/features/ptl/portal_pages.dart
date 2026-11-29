import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import '../../api/http_client.dart' show newIdempotencyKey;
import '../../api/labels.dart';
import '../../app/shell.dart';
import '../../auth/auth_state.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/download.dart';
import '../../widgets/loader.dart';
import '../fac/fac_pages.dart' show dDay;

Tone sevTone(Object? s) => switch ('$s') { 'OVERDUE' || 'RED' => Tone.danger, 'YELLOW' => Tone.warn, _ => Tone.ok };

const _portalNav = [
  ('/portal', '내 시설물', Icons.apartment),
  ('/portal/reports', '납품 보고서', Icons.description),
  ('/portal/requests', '서비스 요청', Icons.support_agent),
  ('/portal/notifications', '알림', Icons.notifications),
];

/// 고객 포털 틀(고객 전용) — 서버는 고객사 번호(X-Client-Org-Id · RLS)로 자기 자료만 준다
class PortalShell extends StatelessWidget {
  const PortalShell({super.key, required this.path, required this.child});
  final String path;
  final Widget child;
  @override
  Widget build(BuildContext context) {
    final s = context.watch<AuthState>().session;
    return LayoutBuilder(builder: (context, c) {
      final wide = c.maxWidth >= kWideBreakpoint;
      final idx = _portalNav.indexWhere((n) => n.$1 == path).clamp(0, _portalNav.length - 1);
      void go(int i) => Navigator.of(context).pushNamedAndRemoveUntil(_portalNav[i].$1, (r) => false);
      final top = Row(children: [
        Text('고객 포털 · ${s?.name ?? ''}', style: Theme.of(context).textTheme.titleMedium),
        const Spacer(),
        const Flexible(child: UserPicker()),
        const ThemeToggle(),
      ]);
      if (wide) {
        return Scaffold(
          body: Row(children: [
            NavigationRail(
              selectedIndex: idx,
              labelType: NavigationRailLabelType.all,
              onDestinationSelected: go,
              destinations: [for (final n in _portalNav) NavigationRailDestination(icon: Icon(n.$3), label: Text(n.$2))],
            ),
            const VerticalDivider(width: 1),
            Expanded(child: Column(children: [Padding(padding: const EdgeInsets.all(8), child: top), const Divider(height: 1), Expanded(child: child)])),
          ]),
        );
      }
      return Scaffold(
        appBar: AppBar(title: const Text('고객 포털'), actions: const [ThemeToggle()]),
        body: Column(children: [const Padding(padding: EdgeInsets.all(4), child: UserPicker()), Expanded(child: child)]),
        bottomNavigationBar: NavigationBar(
          selectedIndex: idx,
          onDestinationSelected: go,
          destinations: [for (final n in _portalNav) NavigationDestination(icon: Icon(n.$3), label: n.$2)],
        ),
      );
    });
  }
}

class PortalHomePage extends StatelessWidget {
  const PortalHomePage({super.key});
  @override
  Widget build(BuildContext context) => PageScaffold(title: '내 시설물', children: [
        Loader<List<Json>>(
          load: () => context.api.ptl.buildings(),
          builder: (context, rows, _) => Section(
            title: '시설물',
            child: DataTableView<Json>(rows: rows, columns: [
              Col('건물', (b) => '${b['name']} ${b['dongName']}'),
              jc('주소', 'roadAddress'),
              Col('안전등급', (b) => b['currentGrade'], text: (b) => '${b['currentGrade'] ?? '—'} ${b['gradePerformedOn'] == null ? '' : '(${b['gradePerformedOn']})'}'),
              Col('다음 점검', (b) => asJson(b['nextInspection'])['dueDate'], cell: (b) {
                final n = asJson(b['nextInspection']);
                if (n.isEmpty) return const Text('—');
                return Row(mainAxisSize: MainAxisSize.min, children: [
                  StatusBadge(dDay(n['dDay'] as num?).$1, tone: sevTone(n['severity'])),
                  const SizedBox(width: 6),
                  Text('${lbl(facInspectionTypeLabel, n['inspectionType'])} ${n['dueDate']}'),
                ]);
              }),
              jc('상태', 'status'),
            ]),
          ),
        ),
        Loader<List<Json>>(
          load: () => context.api.ptl.schedule(),
          builder: (context, rows, _) => Section(
            title: '점검 일정',
            child: DataTableView<Json>(rows: rows, columns: [
              Col('D-day', (d) => d['dDay'], cell: (d) => StatusBadge(dDay(d['dDay'] as num?).$1, tone: sevTone(d['severity']))),
              jc('건물', 'buildingName'),
              jc('점검 종류', 'inspectionType', fmt: (v) => lbl(facInspectionTypeLabel, v)),
              jc('도래일', 'dueDate'),
            ]),
          ),
        ),
      ]);
}

class PortalReportsPage extends StatelessWidget {
  const PortalReportsPage({super.key});
  @override
  Widget build(BuildContext context) => PageScaffold(title: '납품 보고서', children: [
        const Banner2('내려받을 때마다 PDF 에 고객사 번호 · 시각 · 다운로드 번호가 찍힙니다(워터마크).'),
        Loader<List<Json>>(
          load: () => context.api.ptl.reports(),
          builder: (context, rows, _) => Section(
            title: '보고서',
            child: DataTableView<Json>(rows: rows, columns: [
              jc('제목', 'title'),
              jc('종류', 'reportType', fmt: (v) => lbl(rptReportTypeLabel, v)),
              jc('Rev', 'revNo', numeric: true),
              jc('점검일', 'inspectionDate'),
              jc('안전등급', 'safetyGrade'),
              jc('납품', 'deliveredAt', fmt: fmtDateTime),
              Col('상태', (r) => r['status'], cell: (r) => StatusBadge('${r['status']}${r['banner'] == null ? '' : ' — ${r['banner']}'}', tone: r['status'] == 'PUBLISHED' ? Tone.ok : Tone.warn)),
            ], actions: (r) => [
              if (r['downloadable'] == true)
                TextButton(
                  onPressed: () => downloadFrom(context, context.api.client, '/ptl/reports/${r['id']}:download', '${r['title']}.pdf', method: 'POST', accept: 'application/pdf'),
                  child: const Text('PDF 받기'),
                ),
            ]),
          ),
        ),
      ]);
}

class PortalRequestsPage extends StatefulWidget {
  const PortalRequestsPage({super.key});
  @override
  State<PortalRequestsPage> createState() => _PortalRequestsPageState();
}

class _PortalRequestsPageState extends State<PortalRequestsPage> {
  int _v = 0;
  Future<void> _new() async {
    final api = context.api.ptl;
    final bs = await api.buildings().catchError((_) => <Json>[]);
    if (!mounted) return;
    final f = await formDialog(context, '새 요청', [
      const FSpec('kind', '종류', kind: FKind.select, options: ptlKindLabel),
      FSpec('facilityId', '시설물', kind: FKind.select, options: {'': '(선택 안 함)', for (final b in bs) '${b['id']}': '${b['name']} ${b['dongName']}'}, initial: ''),
      FSpec('reasonCode', '사유(긴급 점검)', kind: FKind.select, options: {'': '—', ...ptlReasonLabel}, initial: ''),
      const FSpec('description', '내용', kind: FKind.multiline, required: true),
      const FSpec('contactName', '담당자'),
    ], submit: '요청');
    if (f == null || !mounted) return;
    f.removeWhere((k, v) => v == null || v == '');
    await act(context, () => api.submitRequest(f, idempotencyKey: newIdempotencyKey()), ok: (r) => '${lbl(ptlKindLabel, r['kind'])} 접수 — ${r['status']}', then: () => setState(() => _v++));
  }

  @override
  Widget build(BuildContext context) => PageScaffold(title: '서비스 요청', actions: [
        FilledButton.icon(key: const ValueKey('ptl-submit'), onPressed: _new, icon: const Icon(Icons.add), label: const Text('새 요청')),
      ], children: [
        Loader<List<Json>>(
          deps: [_v],
          load: () => context.api.ptl.serviceRequests(),
          builder: (context, rows, _) => Section(
            title: '요청 내역',
            child: DataTableView<Json>(rows: rows, columns: [
              jc('접수', 'createdAt', fmt: fmtDateTime),
              jc('종류', 'kind', fmt: (v) => lbl(ptlKindLabel, v)),
              jc('내용', 'description'),
              jc('상태', 'status'),
              jc('SLA', 'slaDueAt', fmt: fmtDateTime),
            ]),
          ),
        ),
      ]);
}

class PortalNotificationsPage extends StatefulWidget {
  const PortalNotificationsPage({super.key});
  @override
  State<PortalNotificationsPage> createState() => _PortalNotificationsPageState();
}

class _PortalNotificationsPageState extends State<PortalNotificationsPage> {
  int _v = 0;
  @override
  Widget build(BuildContext context) => PageScaffold(title: '알림', children: [
        Loader<List<Json>>(
          deps: [_v],
          load: () => context.api.ptl.notifications(),
          builder: (context, rows, _) => Section(
            title: '알림',
            child: DataTableView<Json>(rows: rows, columns: [
              jc('시각', 'createdAt', fmt: fmtDateTime),
              jc('분류', 'category'),
              jc('제목', 'title'),
              jc('내용', 'body'),
              Col('읽음', (n) => n['readAt'], text: (n) => n['readAt'] == null ? '안 읽음' : fmtDateTime(n['readAt'])),
            ], actions: (n) => [
              if (n['readAt'] == null)
                TextButton(onPressed: () => act(context, () => context.api.ptl.markRead('${n['id']}'), ok: (_) => '읽음', then: () => setState(() => _v++)), child: const Text('읽음')),
            ]),
          ),
        ),
      ]);
}
