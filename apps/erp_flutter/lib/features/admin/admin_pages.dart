import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
import '../../auth/dev_users.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/role_gate.dart';

String empName(Object? id) => devUsers.where((u) => u.id == id).map((u) => u.name).firstOrNull ?? short(id);
Map<String, String> get staffOptions => {for (final u in devUsers.where((u) => !u.roles.contains('CUSTOMER'))) u.id: '${u.name} (${u.roles.join(',')})'};

// ------------------------------------------------------------------ 영업팀장 그룹

class SalesGroupPage extends StatefulWidget {
  const SalesGroupPage({super.key});
  @override
  State<SalesGroupPage> createState() => _SalesGroupPageState();
}

class _SalesGroupPageState extends State<SalesGroupPage> {
  int _v = 0;
  void _bump() => setState(() => _v++);

  @override
  Widget build(BuildContext context) => Loader<List<Json>>(
        deps: [_v],
        load: () => context.api.sal.salesGroup(),
        builder: (context, rows, _) => PageScaffold(title: '영업팀장 그룹', actions: [
          FilledButton.icon(
            key: const ValueKey('sg-add'),
            icon: const Icon(Icons.add),
            label: const Text('그룹 등록'),
            onPressed: () async {
              final f = await formDialog(context, '그룹 등록', [
                FSpec('employeeId', '직원', kind: FKind.select, options: staffOptions),
                FSpec('groupCode', '그룹', kind: FKind.select, options: adminSalesGroupLabel),
                const FSpec('note', '메모'),
              ]);
              if (f == null || !context.mounted) return;
              await act(context, () => context.api.sal.addSalesGroup(f), ok: (_) => '등록', then: _bump);
            },
          ),
        ], children: [
          const Banner2('영업팀장 그룹 소속은 견적 할인 한도 10% 를 씁니다(일반 영업 5%). 그 이상은 임원 승인.'),
          Section(
            title: '소속 목록',
            child: DataTableView<Json>(
              rows: rows,
              columns: [
                Col('직원', (r) => empName(r['employeeId'])),
                jc('그룹', 'groupCode', fmt: (v) => lbl(adminSalesGroupLabel, v)),
                Col('활성', (r) => r['active'], cell: (r) => StatusBadge(r['active'] == true ? '활성' : '비활성', tone: r['active'] == true ? Tone.ok : Tone.none)),
                jc('메모', 'note'),
                jc('등록', 'createdAt', fmt: fmtDateTime),
              ],
              actions: (r) => [
                TextButton(
                  onPressed: () => act(context, () => context.api.sal.updateSalesGroup(r, {'active': r['active'] != true}), ok: (_) => '변경', then: _bump),
                  child: Text(r['active'] == true ? '비활성화' : '활성화'),
                ),
                TextButton(
                  onPressed: () async {
                    final f = await formDialog(context, '메모 수정', [FSpec('note', '메모', initial: r['note'])]);
                    if (f == null || !context.mounted) return;
                    await act(context, () => context.api.sal.updateSalesGroup(r, {'note': f['note'] ?? ''}), ok: (_) => '저장', then: _bump);
                  },
                  child: const Text('수정'),
                ),
              ],
            ),
          ),
        ]),
      );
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
      throw FormatException('전문성 형식 오류: "$t" — 예: RT_PSD=3');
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

  Future<void> _edit(Json? p) async {
    final f = await formDialog(context, p == null ? '검토자 등록' : '검토자 수정 — ${empName(p['employeeId'])}', [
      if (p == null) FSpec('employeeId', '직원', kind: FKind.select, options: staffOptions),
      FSpec('maxOpen', '동시 배정 한도', kind: FKind.number, initial: p?['maxOpen'] ?? 5),
      FSpec('expertise', '전문성(보고서 유형=등급)', initial: p == null ? 'RT_PSD=3' : formatExpertise(p['expertise']), hint: 'RT_PSD=3, RT_PRC=1'),
      FSpec('qualifications', '자격(쉼표)', initial: p == null ? '' : ((p['qualifications'] as List?) ?? const []).join(', ')),
      FSpec('note', '메모', initial: p?['note']),
      FSpec('active', '활성', kind: FKind.check, initial: p?['active'] ?? true),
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
        ok: (_) => '저장', then: _bump);
  }

  @override
  Widget build(BuildContext context) => Loader<List<Json>>(
        deps: [_v],
        load: () => context.api.qar.reviewerProfiles(),
        builder: (context, rows, _) => PageScaffold(title: 'QA 검토자', actions: [
          FilledButton.icon(onPressed: () => _edit(null), icon: const Icon(Icons.add), label: const Text('검토자 등록')),
        ], children: [
          Section(
            title: '검토자 목록',
            child: DataTableView<Json>(rows: rows, columns: [
              Col('직원', (r) => empName(r['employeeId'])),
              jc('단계', 'stepCode'),
              Col('활성', (r) => r['active'], text: (r) => r['active'] == true ? '활성' : '비활성'),
              jc('동시 배정 한도', 'maxOpen', numeric: true),
              jc('진행 중 배정', 'openAssignments', numeric: true),
              Col('전문성', (r) => formatExpertise(r['expertise'])),
              Col('자격', (r) => ((r['qualifications'] as List?) ?? const []).join(', ')),
              jc('메모', 'note'),
            ], actions: (r) => [
              TextButton(onPressed: () => _edit(r), child: const Text('수정')),
              TextButton(
                onPressed: () => act(context, () => context.api.qar.updateReviewer(r, {'active': r['active'] != true}), ok: (_) => '변경', then: _bump),
                child: Text(r['active'] == true ? '비활성화' : '활성화'),
              ),
            ]),
          ),
        ]),
      );
}

// ------------------------------------------------------------------ 표준 노임 단가 · 요율

const rateKindLabel = {'STD_LABOR': '표준 노임 일 단가', 'OVERHEAD_PCT': '제경비율', 'TECHFEE_PCT': '기술료율', 'EQUIP_DAILY': '장비 손료(일)'};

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
    final f = await formDialog(context, '초안 등록 (ADMIN) — ${rateKindLabel[_kind]}', [
      _kind == 'STD_LABOR'
          ? FSpec('keyCode', '등급', kind: FKind.select, options: adminGradeLabel, initial: 'INTER')
          : FSpec('keyCode', 'key code', initial: _kind == 'EQUIP_DAILY' ? '' : 'DEFAULT', required: true),
      FSpec('value', _kind.endsWith('_PCT') ? '값(비율, 예 1.1 = 110%)' : '값(원)', kind: FKind.number, required: true),
      FSpec('validFrom', '시행일', kind: FKind.date, initial: todayIso(), required: true),
      const FSpec('validTo', '종료일(없으면 비움)', kind: FKind.date),
      const FSpec('sourceRef', '근거', initial: '⚠️ 예시 — ', required: true),
    ], submit: '등록');
    if (f == null || !mounted) return;
    await act(context, () => context.api.cst.registerRate({...f, 'rateKind': _kind}), ok: (r) => '초안 등록 ${r['keyCode']}', then: _bump);
  }

  @override
  Widget build(BuildContext context) => RoleGate(
        roles: const ['ADMIN', 'EXEC', 'FIN', 'SYSADMIN'],
        what: '표준 노임 단가',
        child: _body(context),
      );

  Widget _body(BuildContext context) => Loader<List<Json>>(
        deps: [_kind, _v],
        load: () => context.api.cst.rates(kind: _kind),
        builder: (context, rows, _) {
          final today = todayIso();
          return PageScaffold(title: '표준 노임 단가', actions: [
            SizedBox(
              width: 220,
              child: DropdownButtonFormField<String>(
                initialValue: _kind,
                isExpanded: true, // 글자 200 % 에서 넘치지 않게(WCAG 1.4.4)
                decoration: const InputDecoration(labelText: '요율 종류', isDense: true),
                items: [for (final e in rateKindLabel.entries) DropdownMenuItem(value: e.key, child: Text(e.value))],
                onChanged: (v) => setState(() => _kind = v ?? _kind),
              ),
            ),
            if (context.hasRole(['ADMIN'])) FilledButton.icon(onPressed: _register, icon: const Icon(Icons.add), label: const Text('초안 등록')),
          ], children: [
            const Banner2('초안(ADMIN) → 승인(EXEC, 등록자 본인 불가 — 4-eyes). 승인된 단가만 원가 계산에 쓰입니다.'),
            Section(
              title: '${rateKindLabel[_kind]} 목록',
              child: DataTableView<Json>(rows: rows, columns: [
                Col('key', (r) => r['keyCode'], text: (r) => _kind == 'STD_LABOR' && adminGradeLabel[r['keyCode']] != null ? '${r['keyCode']} (${adminGradeLabel[r['keyCode']]})' : '${r['keyCode']}'),
                jc('값', 'value', fmt: (v) => _kind.endsWith('_PCT') ? fmtNum(v, 4) : fmtMoney(v), numeric: true),
                Col('기간', (r) => r['validFrom'], text: (r) => '${r['validFrom']} ~ ${r['validTo'] ?? ''}'),
                Col('상태', (r) => r['status'], cell: (r) => Row(mainAxisSize: MainAxisSize.min, children: [
                      StatusBadge(lbl(adminRateStatusLabel, r['status']), tone: r['status'] == 'APPROVED' ? Tone.ok : (r['status'] == 'REJECTED' ? Tone.danger : Tone.warn)),
                      if (rateInEffect(r, today)) const Padding(padding: EdgeInsets.only(left: 4), child: StatusBadge('시행 중', tone: Tone.info)),
                    ])),
                jc('근거', 'sourceRef'),
                Col('등록', (r) => empName(r['createdBy'])),
                Col('승인', (r) => r['approvedBy'] == null ? '' : empName(r['approvedBy'])),
                jc('반려 사유', 'rejectReason'),
              ], actions: (r) {
                // 4-eyes: 등록자 본인은 승인할 수 없다(서버 V0038 도 거부)
                final mine = selfApprovalBlock(context.me, [r['createdBy']], '등록자는 승인할 수 없습니다(4-eyes)');
                final isExec = context.hasRole(['EXEC']), isAdmin = context.hasRole(['ADMIN']);
                return [
                if (r['status'] == 'DRAFT' && isExec) ...[
                  Tooltip(
                    message: mine ?? '',
                    child: TextButton(
                      key: ValueKey('rate-approve-${r['id']}'),
                      onPressed: mine != null ? null : () => act(context, () => context.api.cst.approveRate(r), ok: (_) => '승인', then: _bump),
                      child: const Text('승인'),
                    ),
                  ),
                  TextButton(
                    onPressed: () async {
                      final f = await formDialog(context, '반려', [const FSpec('reason', '사유', required: true)], submit: '반려');
                      if (f == null || !context.mounted) return;
                      await act(context, () => context.api.cst.rejectRate(r, f['reason']), ok: (_) => '반려', then: _bump);
                    },
                    child: const Text('반려'),
                  ),
                ],
                if (r['status'] == 'DRAFT' && isAdmin)
                  TextButton(
                    key: ValueKey('rate-edit-${r['id']}'),
                    onPressed: () async {
                      final f = await formDialog(context, '초안 수정', [
                        FSpec('value', '값', kind: FKind.number, initial: r['value']),
                        FSpec('validFrom', '시행일', kind: FKind.date, initial: r['validFrom']),
                        FSpec('validTo', '종료일(없으면 비움)', kind: FKind.date, initial: r['validTo']),
                        FSpec('sourceRef', '근거', initial: r['sourceRef']),
                      ]);
                      if (f == null || !context.mounted) return;
                      await act(context, () => context.api.cst.editRate(r, f), ok: (_) => '수정', then: _bump);
                    },
                    child: const Text('수정'),
                  ),
                if (isAdmin && rateCanRetire(r, today))
                  TextButton(
                    onPressed: () async {
                      final f = await formDialog(context, '종료(retire)', [FSpec('validTo', '종료일', kind: FKind.date, initial: today, required: true)], submit: '종료');
                      if (f == null || !context.mounted) return;
                      await act(context, () => context.api.cst.retireRate(r, f['validTo']), ok: (_) => '종료일 설정', then: _bump);
                    },
                    child: const Text('종료'),
                  ),
              ];
              }),
            ),
          ]);
        },
      );
}
