import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart';
import '../../api/i18n_fx_api.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';

/// 외화 원가요소(인건비 제외 — 인건비는 타임시트가 유일한 원천). 이름은 현재 화면 언어(묶음 AB 에서 getter 로, 키 순서 · ko 값은 예전과 같음)
Map<String, String> get fxCostElements {
  final t = AppLocale.strings;
  return {
    'SUBCONTRACT': t.cstFxeSubcontract,
    'TRAVEL': t.cstFxeTravel,
    'LODGING': t.cstFxeLodging,
    'VEHICLE': t.cstFxeVehicle,
    'EQUIP_USE': t.cstFxeEquipUse,
    'MATERIAL_TEST': t.cstFxeMaterialTest,
    'DRONE': t.cstFxeDrone,
    'PRINTING': t.cstFxePrinting,
    'OTHER': t.cstFxeOther,
  };
}

/// /cst/fx-rates — 다통화 원가(해외 · 다국어 지원, 2026-12-03): 환율 수동 입력 · 계약 통화 · 외화 원가 · KRW/원통화 두 벌 보기.
/// 환율은 사람이 일자 · 출처와 함께 넣는다(외부 환율 API 호출 없음). 금액은 서버 BigDecimal 규칙(ISO 4217 자릿수 · KRW 원 단위 HALF_UP 1회).
class CstFxPage extends StatefulWidget {
  const CstFxPage({super.key});
  @override
  State<CstFxPage> createState() => _CstFxPageState();
}

class _CstFxPageState extends State<CstFxPage> {
  String? _cur;
  String? _pid;
  int _v = 0;
  void _bump() => setState(() => _v++);

  CstFxApi get _api => CstFxApi(context.api.client);

  Future<void> _registerFx(List<Json> currencies) async {
    final t = context.l10n;
    final opts = {for (final c in currencies.where((c) => c['code'] != 'KRW')) '${c['code']}': t.cstRateCurOption('${c['code']}', '${c['name']}', '${c['minorDigits']}')};
    final f = await formDialog(context, t.cstRateDialog, [
      FSpec('currency', t.cstRateCurrency, kind: FKind.select, options: opts.isEmpty ? const {'USD': 'USD'} : opts, initial: opts.keys.firstOrNull ?? 'USD'),
      FSpec('rateDate', t.cstRateDate, kind: FKind.date, initial: todayIso(), required: true),
      FSpec('krwPerUnit', t.cstRateKrwPerUnit, required: true, hint: t.cstRateKrwHint),
      FSpec('source', t.cstRateSource, required: true, hint: t.cstRateSourceHint),
      FSpec('note', t.cstRateMemo, kind: FKind.multiline),
    ], submit: t.cstRateSubmit, note: t.cstRateNote);
    if (f == null || !mounted) return;
    await act(context, () => _api.registerFx({...f, 'krwPerUnit': '${f['krwPerUnit']}'.trim()}),
        ok: (r) => '${r['currency']} ${r['rateDate']} = ${r['krwPerUnit']} KRW', then: _bump);
  }

  @override
  Widget build(BuildContext context) {
    final canFx = context.hasRole(['FIN', 'ADMIN']);
    final t = context.l10n;
    return PageScaffold(title: t.cstRateTitle, children: [
      Banner2(t.cstRateBanner),
      Loader<List<Json>>(
        deps: [_v],
        load: () => _api.currencies(),
        builder: (context, currencies, _) => Section(
          title: t.cstRateSectionTitle,
          actions: [
            SizedBox(
              width: 160,
              child: DropdownButtonFormField<String>(
                key: const ValueKey('fx-currency-filter'),
                initialValue: _cur,
                isExpanded: true,
                decoration: InputDecoration(labelText: t.cstRateCurrency, isDense: true),
                items: [
                  DropdownMenuItem<String>(value: null, child: Text(t.cstRateAll)),
                  for (final c in currencies.where((c) => c['code'] != 'KRW')) DropdownMenuItem(value: '${c['code']}', child: Text('${c['code']}')),
                ],
                onChanged: (v) => setState(() => _cur = v),
              ),
            ),
            if (canFx) FilledButton(key: const ValueKey('fx-register'), onPressed: () => _registerFx(currencies), child: Text(t.cstRateEnterBtn)),
          ],
          child: Loader<List<Json>>(
            deps: [_v, _cur],
            load: () => _api.fxRates(currency: _cur),
            builder: (context, rows, _) => DataTableView<Json>(rows: rows, empty: t.cstRateEmpty, columns: [
              jc(t.cstRateCurrency, 'currency'),
              jc(t.cstRateColDate, 'rateDate'),
              jc(t.cstRateColKrwPerUnit, 'krwPerUnit', numeric: true),
              jc(t.cstRateSource, 'source'),
              Col(t.cstRateColCorrection, (r) => r['superseded'] == true ? t.cstRateSuperseded : (r['supersedes'] != null ? t.cstRateCorrectionRow : ''),
                  cell: (r) => r['superseded'] == true ? StatusBadge(t.cstRateSuperseded, tone: Tone.warn) : Text(r['supersedes'] != null ? t.cstRateCorrectionRow : '')),
              jc(t.cstRateColEntered, 'enteredAt', fmt: fmtDateTime),
            ]),
          ),
        ),
      ),
      Section(
        title: t.cstPerColProject,
        actions: [ProjectPicker(value: _pid, onChanged: (v) => setState(() => _pid = v))],
        child: _pid == null ? Text(t.cstCurPickProject) : ProjectCurrencyPanel(projectId: _pid!, v: _v, onChanged: _bump),
      ),
      FxRevaluationSection(projectId: _pid, v: _v, onChanged: _bump),
    ]);
  }
}

/// 외화환산손익(미실현) 평가 — 실행(재무 · 경영지원) · 기록 보기. 원장에는 직전 평가 역분개 + 새 누계로 남는다(V0073).
class FxRevaluationSection extends StatelessWidget {
  const FxRevaluationSection({super.key, required this.projectId, required this.v, required this.onChanged});
  final String? projectId;
  final int v;
  final VoidCallback onChanged;

  Future<void> _run(BuildContext context) async {
    final t = context.l10n;
    final f = await formDialog(context, t.cstRevalDialog, [
      FSpec('valuationDate', t.cstRevalDate, kind: FKind.date, initial: todayIso(), required: true),
      FSpec('currency', t.cstRevalCurrency, kind: FKind.select, options: {'': t.cstRateAll, 'USD': 'USD', 'VND': 'VND', 'KGS': 'KGS', 'EUR': 'EUR', 'JPY': 'JPY'}, initial: ''),
      if (projectId != null) FSpec('onlyProject', t.cstRevalOnlyProject, kind: FKind.check, initial: true),
      FSpec('note', t.cstRateMemo),
    ], submit: t.cstRevalSubmit, note: t.cstRevalNote);
    if (f == null || !context.mounted) return;
    final body = <String, dynamic>{
      'valuationDate': f['valuationDate'],
      if ('${f['currency'] ?? ''}'.isNotEmpty) 'currency': f['currency'],
      if (f['onlyProject'] == true && projectId != null) 'projectId': projectId,
      if ('${f['note'] ?? ''}'.trim().isNotEmpty) 'note': f['note'],
    };
    await act(context, () => CstFxApi(context.api.client).runRevaluation(body), ok: revaluationSummary, then: onChanged);
  }

  @override
  Widget build(BuildContext context) {
    final canRun = context.hasRole(['FIN', 'ADMIN']);
    final canReadAll = context.hasRole(['EXEC', 'FIN', 'ADMIN', 'AUDITOR', 'SYSADMIN']);
    final api = CstFxApi(context.api.client);
    final t = context.l10n;
    return Section(
      title: t.cstRevalTitle,
      actions: [
        if (canRun) FilledButton(key: const ValueKey('fx-reval-run'), onPressed: () => _run(context), child: Text(t.cstRevalRun)),
      ],
      child: !canReadAll && projectId == null
          ? Text(t.cstRevalPickProject)
          : Loader<List<Json>>(
              deps: [projectId, v],
              load: () => canReadAll ? api.revaluations(projectId: projectId) : api.projectRevaluations(projectId!),
              builder: (context, rows, _) => DataTableView<Json>(
                tableKey: const ValueKey('fx-revaluations'),
                rows: rows,
                empty: t.cstRevalEmpty,
                columns: [
                  jc(t.cstRevalDate, 'valuationDate'),
                  jc(t.cstPerColProject, 'projectNo'),
                  jc(t.cstRateCurrency, 'currency'),
                  Col(t.cstRevalColContractOrig, (r) => r['contractAmountOrig'], text: (r) => fmtCurrency(r['contractAmountOrig'], '${r['currency']}'), numeric: true),
                  Col(t.cstRevalColContractKrw, (r) => r['contractAmountKrw'], text: (r) => fmtCurrency(r['contractAmountKrw'], 'KRW'), numeric: true),
                  Col(t.cstRevalColRate, (r) => r['valuationFxRate'], text: (r) => '${r['valuationFxRate']} (${r['valuationRateDate']})'),
                  Col(t.cstRevalColDiff, (r) => r['differenceKrw'], text: (r) => fmtCurrency(r['differenceKrw'], 'KRW'), numeric: true),
                  Col(t.cstRevalColDelta, (r) => r['deltaKrw'], text: (r) => fmtCurrency(r['deltaKrw'], 'KRW'), numeric: true),
                  Col(t.cstRevalColTrigger, (r) => r['trigger'], text: (r) => r['trigger'] == 'PERIOD_CLOSE' ? t.cstRevalPeriodClose : t.cstRevalManual),
                ],
              ),
            ),
    );
  }
}

/// 프로젝트 한 개의 통화 보기 · 계약 통화 · 외화 원가
class ProjectCurrencyPanel extends StatelessWidget {
  const ProjectCurrencyPanel({super.key, required this.projectId, required this.v, required this.onChanged});
  final String projectId;
  final int v;
  final VoidCallback onChanged;

  Future<void> _contractCurrency(BuildContext context, Json rev) async {
    final t = context.l10n;
    final f = await formDialog(context, t.cstCurContractDialog('${rev['revNo']}'), [
      FSpec('currency', t.cstRateCurrency, kind: FKind.select, options: const {'KRW': 'KRW', 'USD': 'USD', 'VND': 'VND', 'KGS': 'KGS', 'EUR': 'EUR', 'JPY': 'JPY'},
          initial: '${rev['contractCurrency'] ?? 'KRW'}'),
      FSpec('amount', t.cstCurAmount, required: true, initial: '${rev['contractAmountOrig'] ?? rev['contractAmountKrw'] ?? ''}', hint: t.cstCurAmountHint),
      FSpec('fxDate', t.cstCurFxDate, kind: FKind.date, initial: todayIso()),
    ], submit: t.cstCurSet, note: t.cstCurContractNote);
    if (f == null || !context.mounted) return;
    await act(context, () => CstFxApi(context.api.client).setContractCurrency(projectId, rev, {
          for (final e in f.entries)
            if ('${e.value ?? ''}'.trim().isNotEmpty) e.key: e.value,
          'amount': '${f['amount']}'.trim(),
        }),
        ok: (r) => t.cstCurContractSet(fmtCurrency(r['contractAmountOrig'] ?? r['contractAmountKrw'], '${r['contractCurrency']}'), fmtCurrency(r['contractAmountKrw'], 'KRW')), then: onChanged);
  }

  Future<void> _foreignCost(BuildContext context) async {
    final t = context.l10n;
    final f = await formDialog(context, t.cstCurCostDialog, [
      FSpec('costElement', t.cstCurCostElement, kind: FKind.select, options: fxCostElements, initial: 'SUBCONTRACT'),
      FSpec('postingDate', t.cstCurPostingDate, kind: FKind.date, initial: todayIso(), required: true),
      FSpec('currency', t.cstRateCurrency, kind: FKind.select, options: const {'USD': 'USD', 'VND': 'VND', 'KGS': 'KGS', 'EUR': 'EUR', 'JPY': 'JPY'}, initial: 'USD'),
      FSpec('origAmount', t.cstCurOrigAmount, required: true, hint: t.cstCurOrigAmountHint),
      FSpec('fxDate', t.cstCurCostFxDate, kind: FKind.date),
      FSpec('wbsCode', t.cstCurWbs),
      FSpec('memo', t.cstRateMemo),
    ], submit: t.cstCurPost, note: t.cstCurCostNote);
    if (f == null || !context.mounted) return;
    final body = <String, dynamic>{
      for (final e in f.entries)
        if ('${e.value ?? ''}'.trim().isNotEmpty) e.key: e.value,
      'origAmount': '${f['origAmount']}'.trim(),
      'sourceId': newIdempotencyKey(),
    };
    await act(context, () => CstFxApi(context.api.client).postForeignCost(projectId, body),
        ok: (r) => r['posted'] == true ? t.cstCurPosted(fmtCurrency(r['origAmount'], '${r['origCurrency']}'), fmtCurrency(r['amountKrw'], 'KRW')) : t.cstCurAlreadyPosted, then: onChanged);
  }

  @override
  Widget build(BuildContext context) {
    final api = CstFxApi(context.api.client);
    final t = context.l10n;
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      Loader<Json>(
        deps: [projectId, v],
        load: () => api.currencyView(projectId),
        builder: (context, d, _) => CurrencyViewCard(data: d),
      ),
      Loader<List<Json>>(
        deps: [projectId, v],
        load: () => context.api.cst.budgets(projectId),
        builder: (context, revs, _) => Section(
          title: t.cstCurBudgetTitle,
          actions: [
            if (context.hasRole(['FIN', 'ADMIN'])) OutlinedButton(key: const ValueKey('fx-foreign-cost'), onPressed: () => _foreignCost(context), child: Text(t.cstCurPostBtn)),
          ],
          child: DataTableView<Json>(rows: revs, searchable: false, empty: t.cstCurNoBudget, columns: [
            jc('Rev', 'revNo', numeric: true),
            jc(t.cstPerColStatus, 'status'),
            Col(t.cstCurColContractCurrency, (r) => r['contractCurrency'] ?? 'KRW'),
            Col(t.cstCurColOrigContract, (r) => r['contractAmountOrig'], text: (r) => r['contractAmountOrig'] == null ? '—' : fmtCurrency(r['contractAmountOrig'], '${r['contractCurrency']}'), numeric: true),
            Col(t.cstCurColKrwContract, (r) => r['contractAmountKrw'], text: (r) => fmtCurrency(r['contractAmountKrw'], 'KRW'), numeric: true),
            Col(t.cstCurColRate, (r) => r['contractFxRate'], text: (r) => r['contractFxRate'] == null ? '—' : '${r['contractFxRate']} (${r['contractFxDate']})'),
          ], actions: (r) => [
            if (r['status'] == 'DRAFT' && context.hasRole(['PM', 'ADMIN', 'FIN']))
              TextButton(onPressed: () => _contractCurrency(context, r), child: Text(t.cstCurColContractCurrency)),
          ]),
        ),
      ),
    ]);
  }
}

/// currency-view 응답 표시 — 수익성 · EVM 을 KRW 와 원통화 두 칸으로
class CurrencyViewCard extends StatelessWidget {
  const CurrencyViewCard({super.key, required this.data});
  final Json data;

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    final cur = '${data['contractCurrency'] ?? 'KRW'}';
    final krw = asJson(data['profitabilityKrw']);
    final orig = asJson(data['profitabilityOrig']);
    final rate = asJson(data['valuationRate']);
    final reval = asJson(data['contractRevaluation']);
    final evm = asJson(data['evm']);
    final evmKrw = asJson(evm['krw']);
    final evmOrig = asJson(evm['orig']);
    final idx = asJson(evm['indices']);
    final rows = <Json>[
      for (final k in const ['contract', 'bac', 'ac', 'margin']) {'metric': k, 'krw': krw[k], 'orig': orig[k]},
      {'metric': 'marginPct', 'krw': krw['marginPct'], 'orig': orig['marginPct'], 'pct': true},
      // 원장에 기록한 외화환산손익(이익 + · 손실 −)과 그것을 더한 마진 — AC · 마진 칸은 그대로
      if (krw.containsKey('fxRevaluation')) {'metric': 'fxRevaluation', 'krw': krw['fxRevaluation']},
      if (krw.containsKey('marginAfterFx')) {'metric': 'marginAfterFx', 'krw': krw['marginAfterFx']},
    ];
    return Section(
      title: t.cstCurViewTitle(cur),
      actions: [
        StatusBadge(t.cstCurBasis('${data['basis'] ?? '—'}'), tone: Tone.info),
        if (rate.isNotEmpty) StatusBadge(t.cstCurValRate('${rate['krwPerUnit']}', '${rate['rateDate']}', '${rate['staleDays']}'), tone: ((rate['staleDays'] as num?) ?? 0) > 7 ? Tone.warn : Tone.ok),
      ],
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        for (final w in (data['warnings'] as List? ?? const [])) Banner2('$w', tone: Tone.warn),
        DataTableView<Json>(
          tableKey: const ValueKey('fx-profitability'),
          rows: rows,
          searchable: false,
          columns: [
            jc(t.cstCurColProfit, 'metric'),
            Col('KRW', (r) => r['krw'], text: (r) => r['pct'] == true ? (r['krw'] == null ? '—' : '${fmtNum(r['krw'])}%') : fmtCurrency(r['krw'], 'KRW'), numeric: true),
            Col(cur, (r) => r['orig'], text: (r) => r['pct'] == true ? (r['orig'] == null ? '—' : '${fmtNum(r['orig'])}%') : fmtCurrency(r['orig'], cur), numeric: true),
          ],
        ),
        if (reval.isNotEmpty)
          KvList({
            t.cstCurKrwAtContract: fmtCurrency(reval['contractKrwAtContract'], 'KRW'),
            t.cstCurKrwAtValuation: fmtCurrency(reval['contractKrwAtValuation'], 'KRW'),
            t.cstCurTranslationDiff: fmtCurrency(reval['differenceKrw'], 'KRW'),
            if (reval.containsKey('recordedKrw')) t.cstCurRecorded: fmtCurrency(reval['recordedKrw'], 'KRW'),
          }),
        const SizedBox(height: 8),
        Text(t.cstCurActualByCurrency, style: Theme.of(context).textTheme.titleSmall),
        DataTableView<Json>(rows: asList(data['actualByCurrency']), searchable: false, empty: t.cstCurNoCost, columns: [
          jc(t.cstRateCurrency, 'currency'),
          Col(t.cstCurOrigAmount, (r) => r['origAmount'], text: (r) => fmtCurrency(r['origAmount'], '${r['currency']}'), numeric: true),
          Col('KRW', (r) => r['amountKrw'], text: (r) => fmtCurrency(r['amountKrw'], 'KRW'), numeric: true),
          jc(t.cstCurColRows, 'rows', numeric: true),
        ]),
        const SizedBox(height: 8),
        Text('EVM (${evm['acBasis'] ?? '—'} · Rev.${evm['budgetRevNo'] ?? '—'} · ${evm['level'] ?? '—'}) — CPI ${fmtNum(idx['cpi'], 3)} · SPI ${fmtNum(idx['spi'], 3)}',
            style: Theme.of(context).textTheme.titleSmall),
        DataTableView<Json>(
          rows: [for (final k in evmKrw.keys) {'metric': k.toUpperCase(), 'krw': evmKrw[k], 'orig': evmOrig[k]}],
          searchable: false,
          empty: t.cstCurNoEvm,
          columns: [
            jc('EVM', 'metric'),
            Col('KRW', (r) => r['krw'], text: (r) => fmtCurrency(r['krw'], 'KRW'), numeric: true),
            Col(cur, (r) => r['orig'], text: (r) => fmtCurrency(r['orig'], cur), numeric: true),
          ],
        ),
      ]),
    );
  }
}
