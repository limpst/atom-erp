import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart';
import '../../api/i18n_fx_api.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';

/// 외화 원가요소(인건비 제외 — 인건비는 타임시트가 유일한 원천)
const fxCostElements = {
  'SUBCONTRACT': '외주(현지)',
  'TRAVEL': '여비',
  'LODGING': '숙박',
  'VEHICLE': '차량',
  'EQUIP_USE': '장비 사용',
  'MATERIAL_TEST': '재료 시험',
  'DRONE': '드론',
  'PRINTING': '인쇄',
  'OTHER': '기타',
};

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
    final opts = {for (final c in currencies.where((c) => c['code'] != 'KRW')) '${c['code']}': '${c['code']} · ${c['name']} (소수 ${c['minorDigits']}자리)'};
    final f = await formDialog(context, '환율 입력 (수동 · 재무/경영지원)', [
      FSpec('currency', '통화', kind: FKind.select, options: opts.isEmpty ? const {'USD': 'USD'} : opts, initial: opts.keys.firstOrNull ?? 'USD'),
      FSpec('rateDate', '환율 일자', kind: FKind.date, initial: todayIso(), required: true),
      const FSpec('krwPerUnit', '1 단위당 KRW (소수 6자리까지)', required: true, hint: '예: 1390.25 · VND 0.054712'),
      const FSpec('source', '출처', required: true, hint: '예: 수동 · 합성 고시표 2026-12-01 매매기준율'),
      const FSpec('note', '메모', kind: FKind.multiline),
    ], submit: '입력', note: '저장한 환율은 고칠 수 없습니다. 틀리면 같은 통화 · 일자로 새 값을 넣습니다(정정).');
    if (f == null || !mounted) return;
    await act(context, () => _api.registerFx({...f, 'krwPerUnit': '${f['krwPerUnit']}'.trim()}),
        ok: (r) => '${r['currency']} ${r['rateDate']} = ${r['krwPerUnit']} KRW', then: _bump);
  }

  @override
  Widget build(BuildContext context) {
    final canFx = context.hasRole(['FIN', 'ADMIN']);
    return PageScaffold(title: '다통화 원가 · 환율', children: [
      const Banner2('해외 실적(동티모르 USD · 베트남 VND · 키르기스스탄 KGS 등)의 계약 · 원가를 KRW 환산과 원통화 두 벌로 봅니다. 환율은 수동 입력이며 외부 API 를 부르지 않습니다.'),
      Loader<List<Json>>(
        deps: [_v],
        load: () => _api.currencies(),
        builder: (context, currencies, _) => Section(
          title: '환율 (외화 1 단위당 KRW)',
          actions: [
            SizedBox(
              width: 160,
              child: DropdownButtonFormField<String>(
                key: const ValueKey('fx-currency-filter'),
                initialValue: _cur,
                isExpanded: true,
                decoration: const InputDecoration(labelText: '통화', isDense: true),
                items: [
                  const DropdownMenuItem<String>(value: null, child: Text('전체')),
                  for (final c in currencies.where((c) => c['code'] != 'KRW')) DropdownMenuItem(value: '${c['code']}', child: Text('${c['code']}')),
                ],
                onChanged: (v) => setState(() => _cur = v),
              ),
            ),
            if (canFx) FilledButton(key: const ValueKey('fx-register'), onPressed: () => _registerFx(currencies), child: const Text('환율 입력')),
          ],
          child: Loader<List<Json>>(
            deps: [_v, _cur],
            load: () => _api.fxRates(currency: _cur),
            builder: (context, rows, _) => DataTableView<Json>(rows: rows, empty: '입력한 환율이 없습니다', columns: [
              jc('통화', 'currency'),
              jc('일자', 'rateDate'),
              jc('KRW/1단위', 'krwPerUnit', numeric: true),
              jc('출처', 'source'),
              Col('정정', (r) => r['superseded'] == true ? '정정됨' : (r['supersedes'] != null ? '정정 행' : ''),
                  cell: (r) => r['superseded'] == true ? const StatusBadge('정정됨', tone: Tone.warn) : Text(r['supersedes'] != null ? '정정 행' : '')),
              jc('입력', 'enteredAt', fmt: fmtDateTime),
            ]),
          ),
        ),
      ),
      Section(
        title: '프로젝트',
        actions: [ProjectPicker(value: _pid, onChanged: (v) => setState(() => _pid = v))],
        child: _pid == null ? const Text('프로젝트를 고르세요') : ProjectCurrencyPanel(projectId: _pid!, v: _v, onChanged: _bump),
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
    final f = await formDialog(context, '외화환산손익 평가 실행 (재무/경영지원)', [
      FSpec('valuationDate', '평가일', kind: FKind.date, initial: todayIso(), required: true),
      const FSpec('currency', '통화(비우면 전체)', kind: FKind.select, options: {'': '전체', 'USD': 'USD', 'VND': 'VND', 'KGS': 'KGS', 'EUR': 'EUR', 'JPY': 'JPY'}, initial: ''),
      if (projectId != null) const FSpec('onlyProject', '고른 프로젝트만', kind: FKind.check, initial: true),
      const FSpec('note', '메모'),
    ], submit: '평가', note: '계약 원통화를 평가일 이전 마지막 환율로 다시 환산한 KRW 와 계약 때 고정한 KRW 의 차이(미실현)를 원장에 남깁니다. '
        '같은 평가일은 한 번만 기록되고, 이전 평가일보다 이른 날은 건너뜁니다. 월 마감 때는 그 달 말일로 자동 평가합니다.');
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
    return Section(
      title: '외화환산손익 (미실현) 평가 기록',
      actions: [
        if (canRun) FilledButton(key: const ValueKey('fx-reval-run'), onPressed: () => _run(context), child: const Text('평가 실행')),
      ],
      child: !canReadAll && projectId == null
          ? const Text('프로젝트를 고르면 그 프로젝트의 평가 기록을 봅니다')
          : Loader<List<Json>>(
              deps: [projectId, v],
              load: () => canReadAll ? api.revaluations(projectId: projectId) : api.projectRevaluations(projectId!),
              builder: (context, rows, _) => DataTableView<Json>(
                tableKey: const ValueKey('fx-revaluations'),
                rows: rows,
                empty: '평가 기록이 없습니다',
                columns: [
                  jc('평가일', 'valuationDate'),
                  jc('프로젝트', 'projectNo'),
                  jc('통화', 'currency'),
                  Col('계약(원통화)', (r) => r['contractAmountOrig'], text: (r) => fmtCurrency(r['contractAmountOrig'], '${r['currency']}'), numeric: true),
                  Col('계약 KRW(고정)', (r) => r['contractAmountKrw'], text: (r) => fmtCurrency(r['contractAmountKrw'], 'KRW'), numeric: true),
                  Col('평가 환율', (r) => r['valuationFxRate'], text: (r) => '${r['valuationFxRate']} (${r['valuationRateDate']})'),
                  Col('환산 차이 누계', (r) => r['differenceKrw'], text: (r) => fmtCurrency(r['differenceKrw'], 'KRW'), numeric: true),
                  Col('이번 변화', (r) => r['deltaKrw'], text: (r) => fmtCurrency(r['deltaKrw'], 'KRW'), numeric: true),
                  Col('실행', (r) => r['trigger'], text: (r) => r['trigger'] == 'PERIOD_CLOSE' ? '월 마감' : '수동'),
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
    final f = await formDialog(context, '계약 통화 지정 — 실행예산 Rev.${rev['revNo']} (초안만)', [
      FSpec('currency', '통화', kind: FKind.select, options: const {'KRW': 'KRW', 'USD': 'USD', 'VND': 'VND', 'KGS': 'KGS', 'EUR': 'EUR', 'JPY': 'JPY'},
          initial: '${rev['contractCurrency'] ?? 'KRW'}'),
      FSpec('amount', '계약 금액(원통화)', required: true, initial: '${rev['contractAmountOrig'] ?? rev['contractAmountKrw'] ?? ''}', hint: 'ISO 4217 소수 자릿수까지'),
      FSpec('fxDate', '환율 기준일(외화)', kind: FKind.date, initial: todayIso()),
    ], submit: '지정', note: '외화면 기준일 이전 마지막 환율로 KRW 계약금액을 다시 계산합니다(원 단위 HALF_UP 1회).');
    if (f == null || !context.mounted) return;
    await act(context, () => CstFxApi(context.api.client).setContractCurrency(projectId, rev, {
          for (final e in f.entries)
            if ('${e.value ?? ''}'.trim().isNotEmpty) e.key: e.value,
          'amount': '${f['amount']}'.trim(),
        }),
        ok: (r) => '계약 ${fmtCurrency(r['contractAmountOrig'] ?? r['contractAmountKrw'], '${r['contractCurrency']}')} → ${fmtCurrency(r['contractAmountKrw'], 'KRW')}', then: onChanged);
  }

  Future<void> _foreignCost(BuildContext context) async {
    final f = await formDialog(context, '외화 원가 전기 (재무/경영지원)', [
      FSpec('costElement', '원가요소', kind: FKind.select, options: fxCostElements, initial: 'SUBCONTRACT'),
      FSpec('postingDate', '전기일', kind: FKind.date, initial: todayIso(), required: true),
      const FSpec('currency', '통화', kind: FKind.select, options: {'USD': 'USD', 'VND': 'VND', 'KGS': 'KGS', 'EUR': 'EUR', 'JPY': 'JPY'}, initial: 'USD'),
      const FSpec('origAmount', '원통화 금액', required: true, hint: 'VND · JPY 는 정수, USD · KGS · EUR 는 소수 2자리까지'),
      const FSpec('fxDate', '환율 기준일(비우면 전기일)', kind: FKind.date),
      const FSpec('wbsCode', 'WBS 코드(선택)'),
      const FSpec('memo', '메모'),
    ], submit: '전기', note: '원장은 고칠 수 없습니다. 틀리면 역분개합니다.');
    if (f == null || !context.mounted) return;
    final body = <String, dynamic>{
      for (final e in f.entries)
        if ('${e.value ?? ''}'.trim().isNotEmpty) e.key: e.value,
      'origAmount': '${f['origAmount']}'.trim(),
      'sourceId': newIdempotencyKey(),
    };
    await act(context, () => CstFxApi(context.api.client).postForeignCost(projectId, body),
        ok: (r) => r['posted'] == true ? '전기 ${fmtCurrency(r['origAmount'], '${r['origCurrency']}')} → ${fmtCurrency(r['amountKrw'], 'KRW')}' : '이미 전기된 원천(멱등)', then: onChanged);
  }

  @override
  Widget build(BuildContext context) {
    final api = CstFxApi(context.api.client);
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
          title: '실행예산 계약 통화',
          actions: [
            if (context.hasRole(['FIN', 'ADMIN'])) OutlinedButton(key: const ValueKey('fx-foreign-cost'), onPressed: () => _foreignCost(context), child: const Text('외화 원가 전기')),
          ],
          child: DataTableView<Json>(rows: revs, searchable: false, empty: '실행예산 판이 없습니다', columns: [
            jc('Rev', 'revNo', numeric: true),
            jc('상태', 'status'),
            Col('계약 통화', (r) => r['contractCurrency'] ?? 'KRW'),
            Col('원통화 계약', (r) => r['contractAmountOrig'], text: (r) => r['contractAmountOrig'] == null ? '—' : fmtCurrency(r['contractAmountOrig'], '${r['contractCurrency']}'), numeric: true),
            Col('KRW 계약', (r) => r['contractAmountKrw'], text: (r) => fmtCurrency(r['contractAmountKrw'], 'KRW'), numeric: true),
            Col('환율', (r) => r['contractFxRate'], text: (r) => r['contractFxRate'] == null ? '—' : '${r['contractFxRate']} (${r['contractFxDate']})'),
          ], actions: (r) => [
            if (r['status'] == 'DRAFT' && context.hasRole(['PM', 'ADMIN', 'FIN']))
              TextButton(onPressed: () => _contractCurrency(context, r), child: const Text('계약 통화')),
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
      title: '수익성 · EVM — KRW 와 원통화($cur)',
      actions: [
        StatusBadge('기준 ${data['basis'] ?? '—'}', tone: Tone.info),
        if (rate.isNotEmpty) StatusBadge('평가 환율 ${rate['krwPerUnit']} (${rate['rateDate']}, ${rate['staleDays']}일 전)', tone: ((rate['staleDays'] as num?) ?? 0) > 7 ? Tone.warn : Tone.ok),
      ],
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        for (final w in (data['warnings'] as List? ?? const [])) Banner2('$w', tone: Tone.warn),
        DataTableView<Json>(
          tableKey: const ValueKey('fx-profitability'),
          rows: rows,
          searchable: false,
          columns: [
            jc('수익성', 'metric'),
            Col('KRW', (r) => r['krw'], text: (r) => r['pct'] == true ? (r['krw'] == null ? '—' : '${fmtNum(r['krw'])}%') : fmtCurrency(r['krw'], 'KRW'), numeric: true),
            Col(cur, (r) => r['orig'], text: (r) => r['pct'] == true ? (r['orig'] == null ? '—' : '${fmtNum(r['orig'])}%') : fmtCurrency(r['orig'], cur), numeric: true),
          ],
        ),
        if (reval.isNotEmpty)
          KvList({
            '계약 KRW(계약 환율)': fmtCurrency(reval['contractKrwAtContract'], 'KRW'),
            '계약 KRW(평가 환율)': fmtCurrency(reval['contractKrwAtValuation'], 'KRW'),
            '환산 차이': fmtCurrency(reval['differenceKrw'], 'KRW'),
            if (reval.containsKey('recordedKrw')) '원장 기록 환산손익(누계)': fmtCurrency(reval['recordedKrw'], 'KRW'),
          }),
        const SizedBox(height: 8),
        Text('원통화별 실적원가', style: Theme.of(context).textTheme.titleSmall),
        DataTableView<Json>(rows: asList(data['actualByCurrency']), searchable: false, empty: '원가 없음', columns: [
          jc('통화', 'currency'),
          Col('원통화 금액', (r) => r['origAmount'], text: (r) => fmtCurrency(r['origAmount'], '${r['currency']}'), numeric: true),
          Col('KRW', (r) => r['amountKrw'], text: (r) => fmtCurrency(r['amountKrw'], 'KRW'), numeric: true),
          jc('행', 'rows', numeric: true),
        ]),
        const SizedBox(height: 8),
        Text('EVM (${evm['acBasis'] ?? '—'} · Rev.${evm['budgetRevNo'] ?? '—'} · ${evm['level'] ?? '—'}) — CPI ${fmtNum(idx['cpi'], 3)} · SPI ${fmtNum(idx['spi'], 3)}',
            style: Theme.of(context).textTheme.titleSmall),
        DataTableView<Json>(
          rows: [for (final k in evmKrw.keys) {'metric': k.toUpperCase(), 'krw': evmKrw[k], 'orig': evmOrig[k]}],
          searchable: false,
          empty: 'EVM 없음(승인된 실행예산 필요)',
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
