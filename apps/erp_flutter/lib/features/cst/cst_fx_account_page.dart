import 'package:material_ui/material_ui.dart';

import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import 'cst_fx_account_api.dart';

/// /cst/fx-account-mappings — 외화환산손익 → 더존 계정과목 매핑(묶음 V, V0081).
/// 회계 담당(FIN · ADMIN)이 회사 · 시행일 · 계정 역할 · 계정 코드 · 계정명을 넣고, EXEC 가 승인(등록자 ≠ 승인자)하면 verified.
/// 계정 역할 = 외화환산이익 · 외화환산손실 · 상대 계정(외화 계약자산 · 채권, 묶음 AA V0088 — 같은 4-eyes 규칙).
/// 더존 전표(지금은 스텁)는 평가일에 유효한 승인 행만 쓴다. 잘못 넣은 행은 고치지 않고 반려 뒤 다시 넣는다.
/// 화면 문구는 ARB `cstFxa…` 키(묶음 AG, docs/I18N.md). 서버에 보내는 값(코드 · 입력값)은 언어와 무관하다.
class CstFxAccountPage extends StatefulWidget {
  const CstFxAccountPage({super.key});
  @override
  State<CstFxAccountPage> createState() => _CstFxAccountPageState();
}

class _CstFxAccountPageState extends State<CstFxAccountPage> {
  int _v = 0;
  String? _status;
  void _bump() => setState(() => _v++);

  CstFxAccountApi get _api => CstFxAccountApi(context.api.client);

  Future<void> _register() async {
    final t = context.l10n;
    final f = await formDialog(context, t.cstFxaRegisterDialog, [
      FSpec('accountRole', t.cstFxaAccountRole, kind: FKind.select, options: fxAccountRoleLabel, initial: 'GAIN'),
      FSpec('effectiveFrom', t.cstFxaEffectiveFrom, kind: FKind.date, initial: todayIso(), required: true),
      FSpec('accountCode', t.cstFxaAccountCode, required: true, hint: t.cstFxaAccountCodeHint),
      FSpec('accountName', t.cstFxaAccountName, required: true),
      FSpec('companyCode', t.cstFxaCompanyCode, hint: t.cstFxaCompanyCodeHint),
      FSpec('source', t.cstFxaSource, hint: t.cstFxaSourceHint),
      FSpec('note', t.cstFxaNote, kind: FKind.multiline),
    ], submit: t.cstFxaRegisterSubmit, note: t.cstFxaRegisterNote);
    if (f == null || !mounted) return;
    final body = <String, dynamic>{
      for (final e in f.entries)
        if ('${e.value ?? ''}'.trim().isNotEmpty) e.key: '${e.value}'.trim(),
    };
    await act(context, () => _api.register(body),
        ok: (r) => t.cstFxaRegistered(fxAccountRoleText(r), '${r['accountCode']}'), then: _bump);
  }

  Future<void> _approve(Json r) async {
    final t = context.l10n;
    if (!await confirm(context, t.cstFxaApproveConfirm(fxAccountRoleText(r), '${r['accountCode']}', '${r['accountName']}', '${r['effectiveFrom']}'),
        ok: t.cstFxaApproveBtn)) {
      return;
    }
    if (!mounted) return;
    await act(context, () => _api.approve('${r['id']}'), ok: (x) => t.cstFxaApproved, then: _bump);
  }

  Future<void> _reject(Json r) async {
    final t = context.l10n;
    final f = await formDialog(context, t.cstFxaRejectDialog('${r['accountCode']}', '${r['accountName']}'),
        [FSpec('reason', t.cstFxaReason, required: true, kind: FKind.multiline)],
        submit: t.cstFxaRejectBtn);
    if (f == null || !mounted) return;
    await act(context, () => _api.reject('${r['id']}', '${f['reason']}'), ok: (x) => t.cstFxaRejected, then: _bump);
  }

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    final canWrite = context.hasRole(['FIN', 'ADMIN']);
    final canApprove = context.hasRole(['EXEC']);
    final roles = fxAccountRoleLabel;
    final statuses = fxMappingStatusLabel;
    return PageScaffold(title: t.cstFxaTitle, actions: [
      if (canWrite) FilledButton(key: const ValueKey('fx-account-register'), onPressed: _register, child: Text(t.cstFxaRegisterBtn)),
    ], children: [
      Banner2(t.cstFxaBanner),
      Loader<Json>(
        deps: [_v],
        load: () => _api.effective(todayIso()),
        builder: (context, e, _) => Section(
          title: t.cstFxaEffectiveTitle('${e['companyCode'] ?? '—'}'),
          child: KvList({
            for (final k in const {'gain': 'GAIN', 'loss': 'LOSS', 'counterAsset': 'COUNTER_ASSET'}.entries)
              roles[k.value]!: e[k.key] is Map
                  ? t.cstFxaEffectiveValue('${e[k.key]['accountCode']}', '${e[k.key]['accountName']}', '${e[k.key]['effectiveFrom']}')
                  : t.cstFxaEffectiveNone,
          }),
        ),
      ),
      Section(
        title: t.cstFxaHistory,
        actions: [
          SizedBox(
            width: 150,
            child: DropdownButtonFormField<String>(
              key: const ValueKey('fx-account-status'),
              initialValue: _status,
              isExpanded: true,
              decoration: InputDecoration(labelText: t.cstFxaStatus, isDense: true),
              items: [
                DropdownMenuItem<String>(value: null, child: Text(t.cstFxaAll)),
                for (final s in statuses.entries) DropdownMenuItem(value: s.key, child: Text(s.value, overflow: TextOverflow.ellipsis)),
              ],
              onChanged: (v) => setState(() => _status = v),
            ),
          ),
        ],
        child: Loader<List<Json>>(
          deps: [_v, _status],
          load: () => _api.mappings(status: _status),
          builder: (context, rows, _) => DataTableView<Json>(
            tableKey: const ValueKey('fx-account-mappings'),
            rows: rows,
            empty: t.cstFxaEmpty,
            columns: [
              jc(t.cstFxaColCompany, 'companyCode'),
              jc(t.cstFxaEffectiveFrom, 'effectiveFrom'),
              Col(t.cstFxaAccountRole, (r) => fxAccountRoleOf(r), text: fxAccountRoleText),
              jc(t.cstFxaColAccountCode, 'accountCode'),
              jc(t.cstFxaAccountName, 'accountName'),
              Col(t.cstFxaStatus, (r) => r['status'], cell: (r) => StatusBadge(statuses[r['status']] ?? '${r['status']}',
                  tone: r['status'] == 'APPROVED' ? Tone.ok : (r['status'] == 'REJECTED' ? Tone.danger : Tone.warn))),
              Col('verified', (r) => r['verified'], text: (r) => r['verified'] == true ? t.cstFxaYes : t.cstFxaNoWarn),
              jc(t.cstFxaSource, 'source'),
              Col(t.cstFxaColDecided, (r) => r['decidedAt'], text: (r) => '${fmtDateTime(r['decidedAt'])} ${r['rejectReason'] ?? ''}'.trim()),
            ],
            actions: (r) => [
              if (canApprove && r['status'] == 'PENDING') ...[
                TextButton(key: ValueKey('fx-account-approve-${r['id']}'), onPressed: () => _approve(r), child: Text(t.cstFxaApproveBtn)),
                TextButton(onPressed: () => _reject(r), child: Text(t.cstFxaRejectBtn)),
              ],
            ],
          ),
        ),
      ),
    ]);
  }
}

/// 월 마감 409(CST-409-041) — 빠진 환율 목록 + "환율 입력" 화면 이동
Future<void> showFxCloseRateMissingDialog(BuildContext context, ProblemError e) {
  final rows = missingFxRates(e);
  final t = context.l10n;
  return showDialog<void>(
    context: context,
    builder: (c) => AlertDialog(
      key: const ValueKey('fx-close-gate'),
      title: Text(t.cstFxaGateTitle),
      content: SingleChildScrollView(
        child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(t.cstFxaGateBody('${e.problem['valuationDate'] ?? ''}', '${e.problem['maxAgeDays'] ?? 7}')),
          const SizedBox(height: 8),
          for (final r in rows) Padding(padding: const EdgeInsets.only(bottom: 4), child: SelectableText(missingFxRateLine(r))),
        ]),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.pop(c), child: Text(t.commonClose)),
        FilledButton(
          key: const ValueKey('fx-close-gate-go'),
          onPressed: () {
            Navigator.pop(c);
            context.go('/cst/fx-rates');
          },
          child: Text(t.cstFxaGateGo),
        ),
      ],
    ),
  );
}
