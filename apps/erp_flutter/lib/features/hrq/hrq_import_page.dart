import 'dart:convert';
import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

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
    return RoleGate(
      roles: const ['ADMIN'],
      what: 'CSV 일괄 업로드',
      child: PageScaffold(
        title: 'CSV 일괄 업로드',
        actions: [
          TextButton(onPressed: () => context.go(_kind == 'DISABILITY' ? '/hrq/disability' : '/hrq/wages'), child: const Text('입력 화면으로')),
        ],
        children: [
          Section(
            title: '1. 종류 · 파일',
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Wrap(spacing: 8, runSpacing: 8, children: [
                for (final e in importKindLabels.entries)
                  ChoiceChip(key: ValueKey('kind-${e.key}'), label: Text(e.value), selected: _kind == e.key, onSelected: (_) => _setKind(e.key)),
              ]),
              const SizedBox(height: 8),
              Text(
                _kind == 'WAGE'
                    ? '칸: ${wageCsvHeader.join(', ')}. 이미 있는 달은 정정이라 correction_reason 필수. 적용 제외 인가(true)면 exempt_basis 필수.'
                    : '칸: ${disabilityCsvHeader.join(', ')}. severity = SEVERE(중증) · MILD(경증). 이미 등록된 사람은 수정이라 reason 필수. '
                        '근거 문서는 CSV 로 못 올립니다 — 장애 정보 입력 화면에서 올리세요.',
              ),
              const SizedBox(height: 8),
              Wrap(spacing: 8, runSpacing: 8, children: [
                OutlinedButton(onPressed: _template, child: const Text('양식 받기')),
                OutlinedButton(key: const ValueKey('import-pick'), onPressed: _pick, child: const Text('파일 고르기')),
              ]),
              const SizedBox(height: 8),
              TextField(
                key: const ValueKey('import-text'),
                controller: _text,
                minLines: 4,
                maxLines: 12,
                onChanged: (_) => setState(() {}),
                decoration: const InputDecoration(labelText: 'CSV 내용(파일을 고르거나 붙여 넣기)', border: OutlineInputBorder()),
              ),
              if (warn.isNotEmpty)
                Padding(
                  padding: const EdgeInsets.only(top: 4),
                  child: Text('⚠️ 수식처럼 보이는 칸이 있는 줄: ${warn.join(', ')} — 서버가 이 줄을 오류로 돌려줍니다',
                      style: TextStyle(color: toneColor(context, Tone.warn))),
                ),
              const SizedBox(height: 8),
              Align(
                alignment: Alignment.centerLeft,
                child: FilledButton(
                  key: const ValueKey('import-preview'),
                  onPressed: _busy || _text.text.trim().isEmpty ? null : _doPreview,
                  child: const Text('미리보기'),
                ),
              ),
            ]),
          ),
          if (_message != null) Semantics(liveRegion: true, child: Padding(padding: const EdgeInsets.only(bottom: 8), child: Text(_message!, key: const ValueKey('import-message')))),
          if (p != null)
            Section(
              title: '2. 미리보기 — ${importKindLabels['${p['kind']}']} ${p['rowCount']}행 · 정상 ${p['okCount']} · 오류 $errors',
              actions: [
                FilledButton(
                  key: const ValueKey('import-confirm'),
                  onPressed: _busy || errors > 0 || p['status'] != 'PREVIEW' ? null : _confirm,
                  child: const Text('확정'),
                ),
                TextButton(onPressed: _busy || p['status'] != 'PREVIEW' ? null : _discard, child: const Text('폐기')),
              ],
              child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                if (errors > 0)
                  Banner2('오류 행 $errors개 — 파일을 고친 뒤 다시 미리보기 하세요. 오류가 있으면 확정할 수 없습니다.', tone: Tone.danger),
                Wrap(spacing: 12, runSpacing: 8, children: [
                  for (final e in asJson(p['actions']).entries) Kpi(importActionLabels[e.key] ?? e.key, '${e.value}행', tone: e.key == 'ERROR' ? Tone.danger : Tone.none),
                ]),
                const SizedBox(height: 8),
                DataTableView<Json>(
                  rows: rows,
                  columns: [
                    Col('줄', (r) => r['lineNo'], numeric: true),
                    Col('사번', (r) => r['empNo']),
                    Col(_kind == 'WAGE' ? '연월' : '인정 시작', (r) => r['key'] ?? ''),
                    Col('동작', (r) => r['action'],
                        cell: (r) => StatusBadge(importActionLabels['${r['action']}'] ?? '${r['action']}',
                            tone: r['action'] == 'ERROR' ? Tone.danger : (r['action'] == 'NOCHANGE' ? Tone.none : Tone.ok))),
                    Col('요약', (r) => r['summary'] ?? ''),
                    Col('오류', (r) => (r['errors'] as List? ?? const []).join(' / ')),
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
      _message = '${f.$1} 읽음 — 미리보기를 누르세요';
    });
  }

  Future<void> _doPreview() async {
    setState(() => _busy = true);
    final r = await act(context, () => _api.preview(_kind, _text.text), ok: (x) => '미리보기 ${x['rowCount']}행 · 오류 ${x['errorCount']}');
    if (!mounted) return;
    setState(() {
      _busy = false;
      if (r != null) {
        _preview = r;
        _message = '미리보기 완료 — 오류 ${r['errorCount']}행';
      }
    });
  }

  Future<void> _confirm() async {
    final p = _preview!;
    if (!await confirm(context, '${p['okCount']}행을 저장합니다. 이력이 남고 되돌리려면 다시 정정해야 합니다. 확정할까요?', ok: '확정')) return;
    if (!mounted) return;
    setState(() => _busy = true);
    final r = await act(context, () => _api.confirmImport(_kind, '${p['batchId']}'), ok: (x) => '확정 ${_appliedText(asJson(x['applied']))}');
    if (!mounted) return;
    setState(() {
      _busy = false;
      if (r != null) {
        _preview = {...p, 'status': 'CONFIRMED'};
        _message = '확정 — ${_appliedText(asJson(r['applied']))}';
      }
    });
  }

  Future<void> _discard() async {
    final p = _preview!;
    final r = await act(context, () => _api.discardImport(_kind, '${p['batchId']}'), ok: (_) => '폐기');
    if (!mounted || r == null) return;
    setState(() {
      _preview = null;
      _message = '미리보기를 폐기했습니다(서버에 남은 사본도 지움)';
    });
  }

  String _appliedText(Json a) => a.entries.map((e) => '${importActionLabels[e.key] ?? e.key} ${e.value}행').join(' · ');
}
