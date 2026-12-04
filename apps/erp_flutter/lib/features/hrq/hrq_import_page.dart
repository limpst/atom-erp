import 'dart:convert';
import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/csv_export.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/download.dart';
import '../../widgets/role_gate.dart';
import 'hrq_input_api.dart';

typedef CsvPicker = Future<(String, Uint8List)?> Function();

Future<(String, Uint8List)?> pickCsvFile() => pickFile(accept: '.csv,text/csv');

/// CSV 일괄 업로드(/hrq/imports?kind=WAGE|DISABILITY, 2026-12-03 묶음 Q) — ADMIN(인사)만.
/// 미리보기 → 확정 두 단계. 오류 행이 하나라도 있으면 확정할 수 없다(고친 파일로 다시 미리보기).
/// `=` `+` `-` `@` 로 시작하는 칸은 스프레드시트가 수식으로 읽을 수 있어 서버가 거절한다(formula injection 방지).
/// 장애 정보 미리보기 응답에는 장애 정도가 없다(기간 · 동작만).
class HrqImportPage extends StatefulWidget {
  const HrqImportPage({super.key, this.initialKind, this.pickCsv = pickCsvFile});
  final String? initialKind;
  final CsvPicker pickCsv;
  @override
  State<HrqImportPage> createState() => _HrqImportPageState();
}

class _HrqImportPageState extends State<HrqImportPage> {
  late String _kind;
  final _text = TextEditingController();
  Json? _preview;
  String? _message;
  bool _busy = false;

  HrqInputApi get _api => context.hrqInput;

  @override
  void initState() {
    super.initState();
    _kind = widget.initialKind == 'DISABILITY' ? 'DISABILITY' : 'WAGE';
  }

  @override
  void dispose() {
    _text.dispose();
    super.dispose();
  }

  void _setKind(String k) => setState(() {
        _kind = k;
        _preview = null;
        _message = null;
      });

  @override
  Widget build(BuildContext context) {
    final p = _preview;
    final rows = [for (final x in (p?['rows'] as List? ?? const [])) asJson(x)];
    final errors = (p?['errorCount'] as num? ?? 0).toInt();
    final warn = formulaLines(_text.text);
    final t = context.l10n;
    return RoleGate(
      roles: const ['ADMIN'],
      what: t.hrqCsvUpload,
      child: PageScaffold(
        title: t.hrqCsvUpload,
        actions: [
          TextButton(onPressed: () => context.go(_kind == 'DISABILITY' ? '/hrq/disability' : '/hrq/wages'), child: Text(t.hrqImpGoInput)),
        ],
        children: [
          Section(
            title: t.hrqImpStep1,
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Wrap(spacing: 8, runSpacing: 8, children: [
                for (final e in importKindLabels.entries)
                  ChoiceChip(key: ValueKey('kind-${e.key}'), label: Text(e.value), selected: _kind == e.key, onSelected: (_) => _setKind(e.key)),
              ]),
              const SizedBox(height: 8),
              Text(
                _kind == 'WAGE'
                    ? t.hrqImpWageHelp(wageCsvHeader.join(', '))
                    : t.hrqImpDisHelp(disabilityCsvHeader.join(', ')),
              ),
              const SizedBox(height: 8),
              Wrap(spacing: 8, runSpacing: 8, children: [
                OutlinedButton(onPressed: _template, child: Text(t.hrqImpTemplate)),
                OutlinedButton(key: const ValueKey('import-pick'), onPressed: _pick, child: Text(t.hrqImpPick)),
              ]),
              const SizedBox(height: 8),
              TextField(
                key: const ValueKey('import-text'),
                controller: _text,
                minLines: 4,
                maxLines: 12,
                onChanged: (_) => setState(() {}),
                decoration: InputDecoration(labelText: t.hrqImpTextLabel, border: const OutlineInputBorder()),
              ),
              if (warn.isNotEmpty)
                Padding(
                  padding: const EdgeInsets.only(top: 4),
                  child: Text(t.hrqImpFormulaWarn(warn.join(', ')),
                      style: TextStyle(color: toneColor(context, Tone.warn))),
                ),
              const SizedBox(height: 8),
              Align(
                alignment: Alignment.centerLeft,
                child: FilledButton(
                  key: const ValueKey('import-preview'),
                  onPressed: _busy || _text.text.trim().isEmpty ? null : _doPreview,
                  child: Text(t.hrqImpPreview),
                ),
              ),
            ]),
          ),
          if (_message != null) Semantics(liveRegion: true, child: Padding(padding: const EdgeInsets.only(bottom: 8), child: Text(_message!, key: const ValueKey('import-message')))),
          if (p != null)
            Section(
              title: t.hrqImpStep2('${importKindLabels['${p['kind']}']}', '${p['rowCount']}', '${p['okCount']}', '$errors'),
              actions: [
                FilledButton(
                  key: const ValueKey('import-confirm'),
                  onPressed: _busy || errors > 0 || p['status'] != 'PREVIEW' ? null : _confirm,
                  child: Text(t.hrqImpConfirm),
                ),
                TextButton(onPressed: _busy || p['status'] != 'PREVIEW' ? null : _discard, child: Text(t.hrqImpDiscard)),
              ],
              child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                if (errors > 0)
                  Banner2(t.hrqImpErrBanner('$errors'), tone: Tone.danger),
                Wrap(spacing: 12, runSpacing: 8, children: [
                  for (final e in asJson(p['actions']).entries) Kpi(importActionLabels[e.key] ?? e.key, t.hrqImpRows('${e.value}'), tone: e.key == 'ERROR' ? Tone.danger : Tone.none),
                ]),
                const SizedBox(height: 8),
                DataTableView<Json>(
                  rows: rows,
                  columns: [
                    Col(t.hrqImpLine, (r) => r['lineNo'], numeric: true),
                    Col(t.hrqEmpNo, (r) => r['empNo']),
                    Col(_kind == 'WAGE' ? t.hrqYearMonth : t.hrqRecognizedFrom, (r) => r['key'] ?? ''),
                    Col(t.hrqImpAction, (r) => r['action'],
                        cell: (r) => StatusBadge(importActionLabels['${r['action']}'] ?? '${r['action']}',
                            tone: r['action'] == 'ERROR' ? Tone.danger : (r['action'] == 'NOCHANGE' ? Tone.none : Tone.ok))),
                    Col(t.hrqImpSummary, (r) => r['summary'] ?? ''),
                    Col(t.hrqError, (r) => (r['errors'] as List? ?? const []).join(' / ')),
                  ],
                ),
              ]),
            ),
        ],
      ),
    );
  }

  void _template() {
    final wage = _kind == 'WAGE';
    exportCsv(context, wage ? 'wage_template.csv' : 'disability_template.csv', wage ? wageCsvHeader : disabilityCsvHeader,
        [wage ? wageCsvExample : disabilityCsvExample]);
  }

  Future<void> _pick() async {
    final f = await widget.pickCsv();
    if (f == null || !mounted) return;
    var text = utf8.decode(f.$2, allowMalformed: true);
    if (text.startsWith('﻿')) text = text.substring(1);
    setState(() {
      _text.text = text;
      _preview = null;
      _message = context.l10n.hrqImpFileRead(f.$1);
    });
  }

  Future<void> _doPreview() async {
    final t = context.l10n;
    setState(() => _busy = true);
    final r = await act(context, () => _api.preview(_kind, _text.text), ok: (x) => t.hrqImpPreviewMsg('${x['rowCount']}', '${x['errorCount']}'));
    if (!mounted) return;
    setState(() {
      _busy = false;
      if (r != null) {
        _preview = r;
        _message = t.hrqImpPreviewDone('${r['errorCount']}');
      }
    });
  }

  Future<void> _confirm() async {
    final p = _preview!;
    final t = context.l10n;
    if (!await confirm(context, t.hrqImpConfirmAsk('${p['okCount']}'), ok: t.hrqImpConfirm)) return;
    if (!mounted) return;
    setState(() => _busy = true);
    final r = await act(context, () => _api.confirmImport(_kind, '${p['batchId']}'), ok: (x) => t.hrqImpConfirmed(_appliedText(t, asJson(x['applied']))));
    if (!mounted) return;
    setState(() {
      _busy = false;
      if (r != null) {
        _preview = {...p, 'status': 'CONFIRMED'};
        _message = t.hrqImpConfirmedMsg(_appliedText(t, asJson(r['applied'])));
      }
    });
  }

  Future<void> _discard() async {
    final p = _preview!;
    final t = context.l10n;
    final r = await act(context, () => _api.discardImport(_kind, '${p['batchId']}'), ok: (_) => t.hrqImpDiscard);
    if (!mounted || r == null) return;
    setState(() {
      _preview = null;
      _message = t.hrqImpDiscarded;
    });
  }

  String _appliedText(AppLocalizations t, Json a) => a.entries.map((e) => t.hrqImpAppliedItem(importActionLabels[e.key] ?? e.key, '${e.value}')).join(' · ');
}
