import 'package:material_ui/material_ui.dart';

import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import 'cst_fx_account_api.dart';

/// /cst/fx-account-mappings — 외화환산손익 → 더존 계정과목 매핑(묶음 V, V0081).
/// 회계 담당(FIN · ADMIN)이 회사 · 시행일 · 계정 역할 · 계정 코드 · 계정명을 넣고, EXEC 가 승인(등록자 ≠ 승인자)하면 verified.
/// 계정 역할 = 외화환산이익 · 외화환산손실 · 상대 계정(외화 계약자산 · 채권, 묶음 AA V0088 — 같은 4-eyes 규칙).
/// 더존 전표(지금은 스텁)는 평가일에 유효한 승인 행만 쓴다. 잘못 넣은 행은 고치지 않고 반려 뒤 다시 넣는다.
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
    final f = await formDialog(context, '환산손익 계정 매핑 등록 (재무/경영지원)', [
      const FSpec('accountRole', '계정 역할', kind: FKind.select, options: fxAccountRoleLabel, initial: 'GAIN'),
      FSpec('effectiveFrom', '시행일', kind: FKind.date, initial: todayIso(), required: true),
      const FSpec('accountCode', '더존 계정과목 코드', required: true, hint: '영문 · 숫자 · - 20자 이내'),
      const FSpec('accountName', '계정명', required: true),
      const FSpec('companyCode', '회사 코드(비우면 기본)', hint: '더존 회사 코드'),
      const FSpec('source', '근거', hint: '예: 더존 계정과목표 출력일 · 확인한 사람'),
      const FSpec('note', '메모', kind: FKind.multiline),
    ], submit: '등록', note: '등록한 행은 승인 대기입니다. EXEC 가 승인해야 전표에 쓰입니다. 등록한 사람은 승인할 수 없습니다(4-eyes).');
    if (f == null || !mounted) return;
    final body = <String, dynamic>{
      for (final e in f.entries)
        if ('${e.value ?? ''}'.trim().isNotEmpty) e.key: '${e.value}'.trim(),
    };
    await act(context, () => _api.register(body),
        ok: (r) => '${fxAccountRoleText(r)} ${r['accountCode']} 등록 — 승인 대기', then: _bump);
  }

  Future<void> _approve(Json r) async {
    if (!await confirm(context, '${fxAccountRoleText(r)} → ${r['accountCode']} ${r['accountName']} (시행 ${r['effectiveFrom']}) 를 승인합니다.', ok: '승인')) return;
    if (!mounted) return;
    await act(context, () => _api.approve('${r['id']}'), ok: (x) => '승인 — verified', then: _bump);
  }

  Future<void> _reject(Json r) async {
    final f = await formDialog(context, '반려 — ${r['accountCode']} ${r['accountName']}', [const FSpec('reason', '사유', required: true, kind: FKind.multiline)], submit: '반려');
    if (f == null || !mounted) return;
    await act(context, () => _api.reject('${r['id']}', '${f['reason']}'), ok: (x) => '반려', then: _bump);
  }

  @override
  Widget build(BuildContext context) {
    final canWrite = context.hasRole(['FIN', 'ADMIN']);
    final canApprove = context.hasRole(['EXEC']);
    return PageScaffold(title: '환산손익 계정 매핑 (더존)', actions: [
      if (canWrite) FilledButton(key: const ValueKey('fx-account-register'), onPressed: _register, child: const Text('매핑 등록')),
    ], children: [
      const Banner2('외화환산이익 · 외화환산손실(미실현)을 더존 계정과목 코드에 연결합니다. 값은 회계 담당이 넣고 EXEC 가 승인합니다. '
          '승인 전 행과 반려한 행은 전표에 쓰지 않습니다. 상대 계정(외화 계약자산 · 채권)도 같은 방법으로 넣습니다 — 세 칸 중 하나라도 없으면 전표는 FAILED 기록만 남습니다(평가 · 마감은 그대로).'),
      Loader<Json>(
        deps: [_v],
        load: () => _api.effective(todayIso()),
        builder: (context, e, _) => Section(
          title: '오늘 적용 매핑 (회사 ${e['companyCode'] ?? '—'})',
          child: KvList({
            for (final k in const {'gain': 'GAIN', 'loss': 'LOSS', 'counterAsset': 'COUNTER_ASSET'}.entries)
              fxAccountRoleLabel[k.value]!: e[k.key] is Map ? '${e[k.key]['accountCode']} ${e[k.key]['accountName']} (시행 ${e[k.key]['effectiveFrom']})' : '없음 — 전표를 만들 수 없습니다',
          }),
        ),
      ),
      Section(
        title: '매핑 기록',
        actions: [
          SizedBox(
            width: 150,
            child: DropdownButtonFormField<String>(
              key: const ValueKey('fx-account-status'),
              initialValue: _status,
              isExpanded: true,
              decoration: const InputDecoration(labelText: '상태', isDense: true),
              items: [
                const DropdownMenuItem<String>(value: null, child: Text('전체')),
                for (final s in fxMappingStatusLabel.entries) DropdownMenuItem(value: s.key, child: Text(s.value)),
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
            empty: '등록한 매핑이 없습니다 — 회계 담당이 넣어야 환산손익 전표를 만들 수 있습니다',
            columns: [
              jc('회사', 'companyCode'),
              jc('시행일', 'effectiveFrom'),
              Col('계정 역할', (r) => fxAccountRoleOf(r), text: fxAccountRoleText),
              jc('계정 코드', 'accountCode'),
              jc('계정명', 'accountName'),
              Col('상태', (r) => r['status'], cell: (r) => StatusBadge(fxMappingStatusLabel[r['status']] ?? '${r['status']}',
                  tone: r['status'] == 'APPROVED' ? Tone.ok : (r['status'] == 'REJECTED' ? Tone.danger : Tone.warn))),
              Col('verified', (r) => r['verified'], text: (r) => r['verified'] == true ? '예' : '아니오 ⚠️'),
              jc('근거', 'source'),
              Col('결정', (r) => r['decidedAt'], text: (r) => '${fmtDateTime(r['decidedAt'])} ${r['rejectReason'] ?? ''}'.trim()),
            ],
            actions: (r) => [
              if (canApprove && r['status'] == 'PENDING') ...[
                TextButton(key: ValueKey('fx-account-approve-${r['id']}'), onPressed: () => _approve(r), child: const Text('승인')),
                TextButton(onPressed: () => _reject(r), child: const Text('반려')),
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
  return showDialog<void>(
    context: context,
    builder: (c) => AlertDialog(
      key: const ValueKey('fx-close-gate'),
      title: const Text('마감 불가 — 말일 환율 없음'),
      content: SingleChildScrollView(
        child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text('${e.problem['valuationDate'] ?? ''} 기준 ${e.problem['maxAgeDays'] ?? 7}일 안의 환율이 없는 외화 통화입니다. 환율을 넣은 뒤 다시 마감하세요.'),
          const SizedBox(height: 8),
          for (final r in rows) Padding(padding: const EdgeInsets.only(bottom: 4), child: SelectableText(missingFxRateLine(r))),
        ]),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.pop(c), child: const Text('닫기')),
        FilledButton(
          key: const ValueKey('fx-close-gate-go'),
          onPressed: () {
            Navigator.pop(c);
            context.go('/cst/fx-rates');
          },
          child: const Text('환율 입력'),
        ),
      ],
    ),
  );
}
