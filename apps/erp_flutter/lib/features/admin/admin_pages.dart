import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
import '../../auth/dev_users.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/role_gate.dart';

String empName(Object? id) => devUsers.where((u) => u.id == id).map((u) => u.name).firstOrNull ?? short(id);
Map<String, String> get staffOptions => {for (final u in devUsers.where((u) => !u.roles.contains('CUSTOMER'))) u.id: '${u.name} (${u.roles.join(',')})'};

/// 직원 고르기 목록(묶음 AI, erp-web useEmployees · EmployeeSelect): 직원 대장 GET /hrq/employees 에서 퇴사(RESIGNED)를 빼고 "사번 이름".
/// [exclude] 의 직원은 뺀다(이미 등록된 사람). 대장을 못 읽거나 비어 있으면 dev 사용자 목록([staffOptions])으로 대신한다.
Map<String, String> employeeOptions(List<Json> employees, {Set<String> exclude = const {}}) => {
      for (final e in employees)
        if (e['status'] != 'RESIGNED' && !exclude.contains('${e['id']}')) '${e['id']}': '${e['empNo'] ?? ''} ${e['name'] ?? ''}'.trim(),
    };

Future<Map<String, String>> loadStaffOptions(BuildContext context, {Set<String> exclude = const {}}) async {
  try {
    final o = employeeOptions(await context.api.hrq.employees(), exclude: exclude);
    if (o.isNotEmpty) return o;
  } catch (_) {}
  return {for (final e in staffOptions.entries) if (!exclude.contains(e.key)) e.key: e.value};
}

// ------------------------------------------------------------------ 영업팀장 그룹

class SalesGroupPage extends StatefulWidget {
  const SalesGroupPage({super.key});
  @override
  State<SalesGroupPage> createState() => _SalesGroupPageState();
}

class _SalesGroupPageState extends State<SalesGroupPage> {
  int _v = 0;
  void _bump() => setState(() => _v++);

  // 관리 화면 = ADMIN 만(erp-web RoleGate, 묶음 AI)
  @override
  Widget build(BuildContext context) => RoleGate(roles: const ['ADMIN'], what: context.l10n.admSalesGroupTitle, child: _page(context));

  Widget _page(BuildContext context) {
    final t = context.l10n;
    return Loader<List<Json>>(
      deps: [_v],
      load: () => context.api.sal.salesGroup(),
      builder: (context, rows, _) => PageScaffold(title: t.admSalesGroupTitle, actions: [
        FilledButton.icon(
          key: const ValueKey('sg-add'),
          icon: const Icon(Icons.add),
          label: Text(t.admSgAdd),
          onPressed: () async {
            final opts = await loadStaffOptions(context, exclude: {for (final r in rows) '${r['employeeId']}'});
            if (!context.mounted) return;
            final f = await formDialog(context, t.admSgAdd, [
              FSpec('employeeId', t.admEmployee, kind: FKind.select, options: opts),
              FSpec('groupCode', t.admGroup, kind: FKind.select, options: adminSalesGroupLabel),
              FSpec('note', t.admNote),
            ]);
            if (f == null || !context.mounted) return;
            await act(context, () => context.api.sal.addSalesGroup(f), ok: (_) => t.admRegistered, then: _bump);
          },
        ),
      ], children: [
        Banner2(t.admSgBanner),
        Section(
          title: t.admSgMembers,
          child: DataTableView<Json>(
            rows: rows,
            columns: [
              Col(t.admEmployee, (r) => empName(r['employeeId'])),
              jc(t.admGroup, 'groupCode', fmt: (v) => lbl(adminSalesGroupLabel, v)),
              Col(t.admActive, (r) => r['active'], cell: (r) => StatusBadge(r['active'] == true ? t.admActive : t.admInactive, tone: r['active'] == true ? Tone.ok : Tone.none)),
              jc(t.admNote, 'note'),
              jc(t.admRegistered, 'createdAt', fmt: fmtDateTime),
            ],
            actions: (r) => [
              TextButton(
                onPressed: () => act(context, () => context.api.sal.updateSalesGroup(r, {'active': r['active'] != true}), ok: (_) => t.admChanged, then: _bump),
                child: Text(r['active'] == true ? t.admDeactivate : t.admActivate),
              ),
              TextButton(
                onPressed: () async {
                  final f = await formDialog(context, t.admEditNote, [FSpec('note', t.admNote, initial: r['note'])]);
                  if (f == null || !context.mounted) return;
                  await act(context, () => context.api.sal.updateSalesGroup(r, {'note': f['note'] ?? ''}), ok: (_) => t.admSaved, then: _bump);
                },
                child: Text(t.admEdit),
              ),
            ],
          ),
        ),
      ]),
    );
  }
}

// ------------------------------------------------------------------ QA 검토자

/// "RT_PSD=3, RT_PRC=1" ↔ {RT_PSD: 3, RT_PRC: 1}
Map<String, int> parseExpertise(String text) {
  final out = <String, int>{};
  for (final part in text.split(RegExp(r'[,\n]'))) {
    final t = part.trim();
    if (t.isEmpty) continue;
    final kv = t.split(RegExp(r'[=:]')).map((x) => x.trim()).toList();
    final n = kv.length > 1 ? int.tryParse(kv[1]) : null;
    if (!RegExp(r'^RT_[A-Z_]{2,20}$').hasMatch(kv[0]) || n == null || n < 0) {
      throw FormatException(AppLocale.strings.admExpertiseFormatError(t));
    }
    out[kv[0]] = n;
  }
  return out;
}

String formatExpertise(Object? e) => asJson(e).entries.map((x) => '${x.key}=${x.value}').join(', ');

class ReviewerProfilesPage extends StatefulWidget {
  const ReviewerProfilesPage({super.key});
  @override
  State<ReviewerProfilesPage> createState() => _ReviewerProfilesPageState();
}

class _ReviewerProfilesPageState extends State<ReviewerProfilesPage> {
  int _v = 0;
  void _bump() => setState(() => _v++);

  Future<void> _edit(Json? p, [List<Json> existing = const []]) async {
    final t = context.l10n;
    // 새 검토자 = 직원 대장에서, 이미 프로필이 있는 직원은 뺀다(erp-web ReviewerProfilesPage)
    final opts = p == null ? await loadStaffOptions(context, exclude: {for (final r in existing) '${r['employeeId']}'}) : const <String, String>{};
    if (!mounted) return;
    final f = await formDialog(context, p == null ? t.admReviewerAdd : t.admReviewerEdit(empName(p['employeeId'])), [
      if (p == null) FSpec('employeeId', t.admEmployee, kind: FKind.select, options: opts),
      FSpec('maxOpen', t.admMaxOpen, kind: FKind.number, initial: p?['maxOpen'] ?? 5),
      FSpec('expertise', t.admExpertiseField, initial: p == null ? 'RT_PSD=3' : formatExpertise(p['expertise']), hint: 'RT_PSD=3, RT_PRC=1'),
      FSpec('qualifications', t.admQualificationsField, initial: p == null ? '' : ((p['qualifications'] as List?) ?? const []).join(', ')),
      FSpec('note', t.admNote, initial: p?['note']),
      FSpec('active', t.admActive, kind: FKind.check, initial: p?['active'] ?? true),
    ]);
    if (f == null || !mounted) return;
    Map<String, int> exp;
    try {
      exp = parseExpertise(f['expertise'] ?? '');
    } on FormatException catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      return;
    }
    final body = {
      'maxOpen': f['maxOpen'],
      'expertise': exp,
      'qualifications': '${f['qualifications'] ?? ''}'.split(',').map((x) => x.trim()).where((x) => x.isNotEmpty).toList(),
      'note': f['note'],
      'active': f['active'],
    };
    if (!mounted) return;
    await act(context, () => p == null ? context.api.qar.createReviewer({...body, 'employeeId': f['employeeId']}) : context.api.qar.updateReviewer(p, body),
        ok: (_) => t.admSaved, then: _bump);
  }

  // 관리 화면 = ADMIN 만(erp-web RoleGate, 묶음 AI)
  @override
  Widget build(BuildContext context) => RoleGate(roles: const ['ADMIN'], what: context.l10n.admQaReviewersTitle, child: _page(context));

  Widget _page(BuildContext context) {
    final t = context.l10n;
    return Loader<List<Json>>(
      deps: [_v],
      load: () => context.api.qar.reviewerProfiles(),
      builder: (context, rows, _) => PageScaffold(title: t.admQaReviewersTitle, actions: [
        FilledButton.icon(key: const ValueKey('qr-add'), onPressed: () => _edit(null, rows), icon: const Icon(Icons.add), label: Text(t.admReviewerAdd)),
      ], children: [
        Section(
          title: t.admReviewerList,
          child: DataTableView<Json>(rows: rows, columns: [
            Col(t.admEmployee, (r) => empName(r['employeeId'])),
            jc(t.admStep, 'stepCode'),
            Col(t.admActive, (r) => r['active'], text: (r) => r['active'] == true ? t.admActive : t.admInactive),
            jc(t.admMaxOpen, 'maxOpen', numeric: true),
            jc(t.admOpenAssignments, 'openAssignments', numeric: true),
            Col(t.admExpertise, (r) => formatExpertise(r['expertise'])),
            Col(t.admQualifications, (r) => ((r['qualifications'] as List?) ?? const []).join(', ')),
            jc(t.admNote, 'note'),
          ], actions: (r) => [
            TextButton(onPressed: () => _edit(r), child: Text(t.admEdit)),
            TextButton(
              onPressed: () => act(context, () => context.api.qar.updateReviewer(r, {'active': r['active'] != true}), ok: (_) => t.admChanged, then: _bump),
              child: Text(r['active'] == true ? t.admDeactivate : t.admActivate),
            ),
          ]),
        ),
      ]),
    );
  }
}

// ------------------------------------------------------------------ 표준 노임 단가 · 요율

/// 요율 종류 이름 — 현재 화면 언어
Map<String, String> get rateKindLabel {
  final t = AppLocale.strings;
  return {'STD_LABOR': t.admRateStdLabor, 'OVERHEAD_PCT': t.admRateOverheadPct, 'TECHFEE_PCT': t.admRateTechfeePct, 'EQUIP_DAILY': t.admRateEquipDaily};
}

bool rateInEffect(Json r, String on) =>
    r['status'] == 'APPROVED' && '${r['validFrom']}'.compareTo(on) <= 0 && (r['validTo'] == null || on.compareTo('${r['validTo']}') < 0);

/// 종료(retire) 가능: 승인됨 + 종료일 없음 또는 오늘 뒤(erp-web 과 같음)
bool rateCanRetire(Json r, String today) =>
    r['status'] == 'APPROVED' && (r['validTo'] == null || '${r['validTo']}'.compareTo(today) > 0);

class LaborRatesPage extends StatefulWidget {
  const LaborRatesPage({super.key});
  @override
  State<LaborRatesPage> createState() => _LaborRatesPageState();
}

class _LaborRatesPageState extends State<LaborRatesPage> {
  String _kind = 'STD_LABOR';
  int _v = 0;
  void _bump() => setState(() => _v++);

  Future<void> _register() async {
    final t = context.l10n;
    final f = await formDialog(context, t.admRateRegisterTitle('${rateKindLabel[_kind]}'), [
      _kind == 'STD_LABOR'
          ? FSpec('keyCode', t.admGrade, kind: FKind.select, options: adminGradeLabel, initial: 'INTER')
          : FSpec('keyCode', 'key code', initial: _kind == 'EQUIP_DAILY' ? '' : 'DEFAULT', required: true),
      FSpec('value', _kind.endsWith('_PCT') ? t.admValuePct : t.admValueWon, kind: FKind.number, required: true),
      FSpec('validFrom', t.admValidFrom, kind: FKind.date, initial: todayIso(), required: true),
      FSpec('validTo', t.admValidToOptional, kind: FKind.date),
      FSpec('sourceRef', t.admSourceRef, initial: t.admSourceRefInitial, required: true),
    ], submit: t.admRegister);
    if (f == null || !mounted) return;
    await act(context, () => context.api.cst.registerRate({...f, 'rateKind': _kind}), ok: (r) => t.admRateRegistered('${r['keyCode']}'), then: _bump);
  }

  @override
  Widget build(BuildContext context) => RoleGate(
        roles: const ['ADMIN', 'EXEC', 'FIN', 'SYSADMIN'],
        what: context.l10n.admLaborRatesTitle,
        child: _body(context),
      );

  Widget _body(BuildContext context) {
    final t = context.l10n;
    return Loader<List<Json>>(
      deps: [_kind, _v],
      load: () => context.api.cst.rates(kind: _kind),
      builder: (context, rows, _) {
        final today = todayIso();
        return PageScaffold(title: t.admLaborRatesTitle, actions: [
          SizedBox(
            width: 220,
            child: DropdownButtonFormField<String>(
              initialValue: _kind,
              isExpanded: true, // 글자 200 % 에서 넘치지 않게(WCAG 1.4.4)
              decoration: InputDecoration(labelText: t.admRateKind, isDense: true),
              items: [for (final e in rateKindLabel.entries) DropdownMenuItem(value: e.key, child: Text(e.value))],
              onChanged: (v) => setState(() => _kind = v ?? _kind),
            ),
          ),
          if (context.hasRole(['ADMIN'])) FilledButton.icon(onPressed: _register, icon: const Icon(Icons.add), label: Text(t.admRateRegisterButton)),
        ], children: [
          Banner2(t.admRateBanner),
          Section(
            title: t.admRateList('${rateKindLabel[_kind]}'),
            child: DataTableView<Json>(rows: rows, columns: [
              Col('key', (r) => r['keyCode'], text: (r) => _kind == 'STD_LABOR' && adminGradeLabel[r['keyCode']] != null ? '${r['keyCode']} (${adminGradeLabel[r['keyCode']]})' : '${r['keyCode']}'),
              jc(t.admValue, 'value', fmt: (v) => _kind.endsWith('_PCT') ? fmtNum(v, 4) : fmtMoney(v), numeric: true),
              Col(t.admPeriod, (r) => r['validFrom'], text: (r) => '${r['validFrom']} ~ ${r['validTo'] ?? ''}'),
              Col(t.admStatus, (r) => r['status'], cell: (r) => Row(mainAxisSize: MainAxisSize.min, children: [
                    StatusBadge(lbl(adminRateStatusLabel, r['status']), tone: r['status'] == 'APPROVED' ? Tone.ok : (r['status'] == 'REJECTED' ? Tone.danger : Tone.warn)),
                    if (rateInEffect(r, today)) Padding(padding: const EdgeInsets.only(left: 4), child: StatusBadge(t.admInEffect, tone: Tone.info)),
                  ])),
              jc(t.admSourceRef, 'sourceRef'),
              Col(t.admRegisteredBy, (r) => empName(r['createdBy'])),
              Col(t.admApprovedBy, (r) => r['approvedBy'] == null ? '' : empName(r['approvedBy'])),
              jc(t.admRejectReason, 'rejectReason'),
            ], actions: (r) {
              // 4-eyes: 등록자 본인은 승인할 수 없다(서버 V0038 도 거부)
              final mine = selfApprovalBlock(context.me, [r['createdBy']], t.admSelfApprovalBlocked);
              final isExec = context.hasRole(['EXEC']), isAdmin = context.hasRole(['ADMIN']);
              return [
                if (r['status'] == 'DRAFT' && isExec) ...[
                  Tooltip(
                    message: mine ?? '',
                    child: TextButton(
                      key: ValueKey('rate-approve-${r['id']}'),
                      onPressed: mine != null ? null : () => act(context, () => context.api.cst.approveRate(r), ok: (_) => t.admApproved, then: _bump),
                      child: Text(t.admApprove),
                    ),
                  ),
                  TextButton(
                    onPressed: () async {
                      final f = await formDialog(context, t.admReject, [FSpec('reason', t.admReason, required: true)], submit: t.admReject);
                      if (f == null || !context.mounted) return;
                      await act(context, () => context.api.cst.rejectRate(r, f['reason']), ok: (_) => t.admRejected, then: _bump);
                    },
                    child: Text(t.admReject),
                  ),
                ],
                if (r['status'] == 'DRAFT' && isAdmin)
                  TextButton(
                    key: ValueKey('rate-edit-${r['id']}'),
                    onPressed: () async {
                      final f = await formDialog(context, t.admEditDraft, [
                        FSpec('value', t.admValue, kind: FKind.number, initial: r['value']),
                        FSpec('validFrom', t.admValidFrom, kind: FKind.date, initial: r['validFrom']),
                        FSpec('validTo', t.admValidToOptional, kind: FKind.date, initial: r['validTo']),
                        FSpec('sourceRef', t.admSourceRef, initial: r['sourceRef']),
                      ]);
                      if (f == null || !context.mounted) return;
                      await act(context, () => context.api.cst.editRate(r, f), ok: (_) => t.admEdited, then: _bump);
                    },
                    child: Text(t.admEdit),
                  ),
                if (isAdmin && rateCanRetire(r, today))
                  TextButton(
                    onPressed: () async {
                      final f = await formDialog(context, t.admRetireTitle, [FSpec('validTo', t.admValidTo, kind: FKind.date, initial: today, required: true)], submit: t.admRetire);
                      if (f == null || !context.mounted) return;
                      await act(context, () => context.api.cst.retireRate(r, f['validTo']), ok: (_) => t.admRetireDone, then: _bump);
                    },
                    child: Text(t.admRetire),
                  ),
              ];
            }),
          ),
        ]);
      },
    );
  }
}
