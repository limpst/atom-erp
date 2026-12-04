import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import '../../api/http_client.dart' show newIdempotencyKey;
import '../../api/labels.dart';
import '../../app/locale_state.dart';
import '../../app/shell.dart';
import '../../auth/auth_state.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/download.dart';
import '../../widgets/loader.dart';
import '../fac/fac_pages.dart' show dDay;

// 고객 포털 — 화면 문구는 ARB `ptl…` 키(ko · en · vi, 2026-12-03 묶음 R). 서버가 준 값(건물 이름 · 제목 · 상태 코드 · 내용)은 번역하지 않는다.
// 번역하지 않는 용어: D-day · Rev · SLA · PDF.

Tone sevTone(Object? s) => switch ('$s') { 'OVERDUE' || 'RED' => Tone.danger, 'YELLOW' => Tone.warn, _ => Tone.ok };

const _portalNav = [
  ('/portal', Icons.apartment),
  ('/portal/reports', Icons.description),
  ('/portal/requests', Icons.support_agent),
  ('/portal/notifications', Icons.notifications),
];

/// 포털 탭 이름(현재 언어)
String portalNavLabel(AppLocalizations t, String path) => switch (path) {
      '/portal/reports' => t.ptlNavReports,
      '/portal/requests' => t.ptlNavRequests,
      '/portal/notifications' => t.ptlNavNotifications,
      _ => t.ptlNavBuildings,
    };

/// 탭 이름 + 알림 탭의 안 읽은 수(erp-web PortalLayout "알림 (N)", 0 이면 붙이지 않는다)
String portalNavLabelWithCount(AppLocalizations t, String path, int unread) =>
    path == '/portal/notifications' && unread > 0 ? '${portalNavLabel(t, path)} ($unread)' : portalNavLabel(t, path);

/// dev 세션인데 고객사 번호(cid)가 없나. oidc 는 토큰에 cid 가 있어 서버가 판단하므로 false.
bool portalMissingOrg(AuthMode mode, Session? s) => mode == AuthMode.dev && (s?.clientOrgId ?? '').isEmpty;

/// 고객 세션이고 고객사 번호가 있을 때만 안 읽은 알림을 묻는다(없으면 0)
Future<int> portalUnreadCount(BuildContext context, AuthMode mode, Session? s) async {
  if (s == null || !s.isCustomer || portalMissingOrg(mode, s)) return 0;
  try {
    return (await context.api.ptl.notifications(unread: true)).where((n) => n['readAt'] == null).length;
  } catch (_) {
    return 0;
  }
}

/// 고객 포털 틀(고객 전용) — 서버는 고객사 번호(X-Client-Org-Id · RLS)로 자기 자료만 준다.
/// 오른쪽 위 언어 메뉴(KO · EN · VI) — 고른 언어는 기기에 저장된다(LocaleState).
class PortalShell extends StatelessWidget {
  const PortalShell({super.key, required this.path, required this.child});
  final String path;
  final Widget child;
  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthState>();
    final s = auth.session;
    final t = context.l10n;
    // 고객사 번호(cid)가 없는 dev 세션 — 서버가 RLS 로 자료를 주지 않는다. 본문 위에 안내(erp-web PortalLayout 은 본문을 바꾼다)
    final body = portalMissingOrg(auth.mode, s)
        ? Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Padding(padding: const EdgeInsets.fromLTRB(8, 8, 8, 0), child: Banner2(t.portalAiNoClientOrg, key: const ValueKey('portal-no-org'), tone: Tone.warn)),
            Expanded(child: child),
          ])
        : child;
    return FutureBuilder<int>(
      future: portalUnreadCount(context, auth.mode, s),
      builder: (context, snap) => _layout(context, s, t, body, snap.data ?? 0),
    );
  }

  Widget _layout(BuildContext context, Session? s, AppLocalizations t, Widget child, int unread) {
    return LayoutBuilder(builder: (context, c) {
      final wide = c.maxWidth >= kWideBreakpoint;
      final idx = _portalNav.indexWhere((n) => n.$1 == path).clamp(0, _portalNav.length - 1);
      void go(int i) => Navigator.of(context).pushNamedAndRemoveUntil(_portalNav[i].$1, (r) => false);
      final top = Row(children: [
        Flexible(child: Text(t.ptlTitleWithName(s?.name ?? ''), style: Theme.of(context).textTheme.titleMedium, overflow: TextOverflow.ellipsis)),
        const Spacer(),
        const Flexible(child: UserPicker()),
        const LocaleMenu(),
        const ThemeToggle(),
      ]);
      if (wide) {
        // 넓은 화면은 AppBar 가 없어 상태 표시줄(시계 · 배터리) 밑으로 그려졌다 — SafeArea 로 비켜 둔다(Android 점검 2026-12-04)
        return Scaffold(
          body: SafeArea(
            key: const ValueKey('portal-wide-safe'),
            child: Row(children: [
              NavigationRail(
                selectedIndex: idx,
                labelType: NavigationRailLabelType.all,
                onDestinationSelected: go,
                destinations: [for (final n in _portalNav) NavigationRailDestination(icon: Icon(n.$2), label: Text(portalNavLabelWithCount(t, n.$1, unread)))],
              ),
              const VerticalDivider(width: 1),
              Expanded(child: Column(children: [Padding(padding: const EdgeInsets.all(8), child: top), const Divider(height: 1), Expanded(child: child)])),
            ]),
          ),
        );
      }
      return Scaffold(
        appBar: AppBar(title: Text(t.ptlTitle), actions: const [LocaleMenu(), ThemeToggle()]),
        body: Column(children: [const Padding(padding: EdgeInsets.all(4), child: UserPicker()), Expanded(child: child)]),
        bottomNavigationBar: NavigationBar(
          selectedIndex: idx,
          onDestinationSelected: go,
          destinations: [for (final n in _portalNav) NavigationDestination(icon: Icon(n.$2), label: portalNavLabelWithCount(t, n.$1, unread))],
        ),
      );
    });
  }
}

class PortalHomePage extends StatelessWidget {
  const PortalHomePage({super.key});
  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return PageScaffold(title: t.ptlNavBuildings, children: [
      Loader<List<Json>>(
        load: () => context.api.ptl.buildings(),
        builder: (context, rows, _) => Section(
          title: t.ptlSectionBuildings,
          child: DataTableView<Json>(rows: rows, columns: [
            Col(t.ptlColBuilding, (b) => '${b['name']} ${b['dongName']}'),
            jc(t.ptlColAddress, 'roadAddress'),
            Col(t.ptlColSafetyGrade, (b) => b['currentGrade'], text: (b) => '${b['currentGrade'] ?? '—'} ${b['gradePerformedOn'] == null ? '' : '(${fmtDate(b['gradePerformedOn'])})'}'),
            Col(t.ptlColNextInspection, (b) => asJson(b['nextInspection'])['dueDate'], cell: (b) {
              final n = asJson(b['nextInspection']);
              if (n.isEmpty) return const Text('—');
              return Row(mainAxisSize: MainAxisSize.min, children: [
                StatusBadge(dDay(n['dDay'] as num?).$1, tone: sevTone(n['severity'])),
                const SizedBox(width: 6),
                Text('${lbl(facInspectionTypeLabel, n['inspectionType'])} ${fmtDate(n['dueDate'])}'),
              ]);
            }),
            jc(t.ptlColStatus, 'status'),
          ]),
        ),
      ),
      Loader<List<Json>>(
        load: () => context.api.ptl.schedule(),
        builder: (context, rows, _) => Section(
          title: t.ptlSectionSchedule,
          child: DataTableView<Json>(rows: rows, columns: [
            Col('D-day', (d) => d['dDay'], cell: (d) => StatusBadge(dDay(d['dDay'] as num?).$1, tone: sevTone(d['severity']))),
            jc(t.ptlColBuilding, 'buildingName'),
            jc(t.ptlColInspectionType, 'inspectionType', fmt: (v) => lbl(facInspectionTypeLabel, v)),
            jc(t.ptlColDueDate, 'dueDate', fmt: fmtDate),
          ]),
        ),
      ),
    ]);
  }
}

/// 내려받기 기록 한 줄(erp-web PortalPages): "파일 · download-id · SHA-256 앞 16자…"
String portalDownloadLine(String name, String? downloadId, String? sha) =>
    '$name · download-id ${downloadId ?? '—'}${sha == null ? '' : ' · SHA-256 ${sha.length > 16 ? '${sha.substring(0, 16)}…' : sha}'}';

class PortalReportsPage extends StatefulWidget {
  const PortalReportsPage({super.key});
  @override
  State<PortalReportsPage> createState() => _PortalReportsPageState();
}

class _PortalReportsPageState extends State<PortalReportsPage> {
  /// 보고서 id → 마지막 내려받기 기록 줄
  final _done = <String, String>{};

  Future<void> _download(Json r) async {
    final t = context.l10n;
    final id = '${r['id']}';
    await act<String>(context, () async {
      try {
        final res = await context.api.ptl.download(id);
        final name = filenameFrom(res.headers['content-disposition'], '${r['title']}.pdf');
        final bytes = res.bytes ?? Uint8List(0);
        final saved = await saveBytes(bytes, name, res.headers['content-type'] ?? 'application/pdf');
        final dl = res.headers['x-download-id'];
        if (mounted) setState(() => _done[id] = portalDownloadLine(name, dl, res.headers['x-content-sha256']));
        return '${savedMessage(t, saved, name, bytes.length)} · download-id ${dl == null ? '—' : short(dl, 8)}';
      } on ProblemError catch (e) {
        // 정정본으로 대체된 보고서(PTL-409-001) — 서버 문구 대신 현재 언어 안내
        if (e.code == 'PTL-409-001') throw ProblemError({...e.problem, 'detail': t.portalAiSuperseded});
        rethrow;
      }
    }, ok: (m) => m);
  }

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return PageScaffold(title: t.ptlNavReports, children: [
      Banner2(t.ptlReportsWatermark),
      Loader<List<Json>>(
        load: () => context.api.ptl.reports(),
        builder: (context, rows, _) => Section(
          title: t.ptlSectionReports,
          child: DataTableView<Json>(rows: rows, columns: [
            jc(t.ptlColTitle, 'title'),
            jc(t.ptlColType, 'reportType', fmt: (v) => lbl(rptReportTypeLabel, v)),
            jc('Rev', 'revNo', numeric: true),
            jc(t.ptlColInspectionDate, 'inspectionDate', fmt: fmtDate),
            jc(t.ptlColSafetyGrade, 'safetyGrade'),
            jc(t.ptlColDelivered, 'deliveredAt', fmt: fmtDateTime),
            Col(t.ptlColStatus, (r) => r['status'], cell: (r) => StatusBadge('${r['status']}${r['banner'] == null ? '' : ' — ${r['banner']}'}', tone: r['status'] == 'PUBLISHED' ? Tone.ok : Tone.warn)),
          ], actions: (r) => [
            if (r['downloadable'] == true)
              TextButton(key: ValueKey('ptl-download-${r['id']}'), onPressed: () => _download(r), child: Text(t.ptlDownloadPdf))
            else
              TextButton(onPressed: null, child: Text(t.portalAiViewOnly)),
          ]),
        ),
      ),
      if (_done.isNotEmpty)
        Section(
          title: t.ptlDownloadPdf,
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            for (final e in _done.entries) SelectableText(e.value, key: ValueKey('ptl-download-line-${e.key}')),
          ]),
        ),
    ]);
  }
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
    final t = context.l10n;
    final f = await formDialog(context, t.ptlNewRequest, [
      FSpec('kind', t.ptlFieldKind, kind: FKind.select, options: ptlKindLabel),
      FSpec('facilityId', t.ptlFieldFacility, kind: FKind.select, options: {'': t.ptlFacilityNone, for (final b in bs) '${b['id']}': '${b['name']} ${b['dongName']}'}, initial: ''),
      FSpec('reasonCode', t.ptlFieldReason, kind: FKind.select, options: {'': '—', ...ptlReasonLabel}, initial: ''),
      FSpec('description', t.ptlFieldDescription, kind: FKind.multiline, required: true),
      FSpec('contactName', t.ptlFieldContact),
    ], submit: t.ptlSubmitRequest);
    if (f == null || !mounted) return;
    f.removeWhere((k, v) => v == null || v == '');
    await act(context, () => api.submitRequest(f, idempotencyKey: newIdempotencyKey()),
        ok: (r) => t.ptlRequestAccepted(lbl(ptlKindLabel, r['kind']), '${r['status']}'), then: () => setState(() => _v++));
  }

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return PageScaffold(title: t.ptlNavRequests, actions: [
      FilledButton.icon(key: const ValueKey('ptl-submit'), onPressed: _new, icon: const Icon(Icons.add), label: Text(t.ptlNewRequest)),
    ], children: [
      Loader<List<Json>>(
        deps: [_v],
        load: () => context.api.ptl.serviceRequests(),
        builder: (context, rows, _) => Section(
          title: t.ptlSectionRequestHistory,
          child: DataTableView<Json>(rows: rows, columns: [
            jc(t.ptlColReceived, 'createdAt', fmt: fmtDateTime),
            jc(t.ptlColType, 'kind', fmt: (v) => lbl(ptlKindLabel, v)),
            jc(t.ptlFieldDescription, 'description'),
            jc(t.ptlColStatus, 'status'),
            jc('SLA', 'slaDueAt', fmt: fmtDateTime),
          ]),
        ),
      ),
    ]);
  }
}

class PortalNotificationsPage extends StatefulWidget {
  const PortalNotificationsPage({super.key});
  @override
  State<PortalNotificationsPage> createState() => _PortalNotificationsPageState();
}

class _PortalNotificationsPageState extends State<PortalNotificationsPage> {
  int _v = 0;
  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return PageScaffold(title: t.ptlNavNotifications, children: [
      Loader<List<Json>>(
        deps: [_v],
        load: () => context.api.ptl.notifications(),
        builder: (context, rows, _) => Section(
          title: t.ptlNavNotifications,
          child: DataTableView<Json>(rows: rows, columns: [
            jc(t.ptlColTime, 'createdAt', fmt: fmtDateTime),
            jc(t.ptlColCategory, 'category'),
            jc(t.ptlColTitle, 'title'),
            jc(t.ptlFieldDescription, 'body'),
            Col(t.ptlColRead, (n) => n['readAt'], text: (n) => n['readAt'] == null ? t.ptlUnread : fmtDateTime(n['readAt'])),
          ], actions: (n) => [
            if (n['readAt'] == null)
              TextButton(
                onPressed: () => act(context, () => context.api.ptl.markRead('${n['id']}'), ok: (_) => t.ptlMarkedRead, then: () => setState(() => _v++)),
                child: Text(t.ptlMarkRead),
              ),
          ]),
        ),
      ),
    ]);
  }
}
