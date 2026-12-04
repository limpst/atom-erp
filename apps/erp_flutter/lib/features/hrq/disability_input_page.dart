import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/download.dart';
import '../../widgets/loader.dart';
import '../../widgets/role_gate.dart';
import 'hrq_input_api.dart';

/// 근거 문서 고르기 — 시험은 가짜 함수를 넘긴다
typedef EvidencePicker = Future<(String, Uint8List)?> Function();

Future<(String, Uint8List)?> pickEvidenceFile() => pickFile(accept: 'application/pdf,image/png,image/jpeg,.pdf,.png,.jpg,.jpeg');

/// 장애 정보 입력(/hrq/disability, 2026-12-03 묶음 Q). 조회 ADMIN · AUDITOR, 입력 ADMIN(인사)만.
/// 장애 정도는 민감정보(개인정보 보호법 제23조) — 목록에는 없고, 한 사람 상세를 열 때만 보인다. 목록 · 상세 · 근거 문서 받기는 감사 기록(VIEW_PII)이 남는다.
/// 수정 · 종료는 덮어쓰지 않고 이력(이벤트)이 쌓인다.
class DisabilityInputPage extends StatefulWidget {
  const DisabilityInputPage({super.key, this.pickEvidence = pickEvidenceFile});
  final EvidencePicker pickEvidence;
  @override
  State<DisabilityInputPage> createState() => _DisabilityInputPageState();
}

class _DisabilityInputPageState extends State<DisabilityInputPage> {
  bool _opened = false;
  String? _detail;
  int _v = 0;
  void _bump() => setState(() => _v++);

  HrqInputApi get _api => context.hrqInput;

  @override
  Widget build(BuildContext context) {
    final canWrite = context.hasRole(['ADMIN']);
    final t = context.l10n;
    return RoleGate(
      roles: const ['ADMIN', 'AUDITOR'],
      what: t.hrqDisabilityInfo,
      child: PageScaffold(
        title: t.hrqDisabilityInput,
        actions: [
          TextButton(onPressed: () => context.go('/hrq/standard-workplace'), child: Text(t.hrqGoStandardWorkplace)),
          if (canWrite) TextButton(onPressed: () => context.go('/hrq/imports?kind=DISABILITY'), child: Text(t.hrqCsvUpload)),
          if (canWrite) FilledButton(key: const ValueKey('disability-register'), onPressed: _register, child: Text(t.hrqNewRegister)),
        ],
        children: [
          Banner2(t.hrqDisBanner, tone: Tone.info),
          if (!_opened)
            Section(
              title: t.hrqDisRegisteredPeople,
              child: Align(
                alignment: Alignment.centerLeft,
                child: OutlinedButton(
                  key: const ValueKey('disability-open-list'),
                  onPressed: () async {
                    if (!await confirm(context, t.hrqDisOpenConfirm, ok: t.hrqOpen)) return;
                    if (mounted) setState(() => _opened = true);
                  },
                  child: Text(t.hrqDisOpenList),
                ),
              ),
            )
          else
            Loader<List<Json>>(
              deps: [_v],
              load: () => _api.disabilityList(),
              builder: (c, rows, _) => Section(
                title: t.hrqDisRegisteredCount('${rows.length}'),
                child: DataTableView<Json>(
                  rows: rows,
                  empty: t.hrqDisEmpty,
                  columns: [
                    Col(t.hrqEmpNo, (r) => r['empNo']),
                    Col(t.hrqMaskedName, (r) => r['maskedName']),
                    Col(t.hrqRecognizedFrom, (r) => r['recognizedOn']),
                    Col(t.hrqRecognizedTo, (r) => r['validTo'] ?? ''),
                    Col(t.hrqStatus, (r) => r['active'] == true ? t.hrqDisValid : t.hrqDisInactive,
                        cell: (r) => StatusBadge(r['active'] == true ? t.hrqDisValid : t.hrqDisInactive, tone: r['active'] == true ? Tone.ok : Tone.none)),
                    Col(t.hrqEvidenceDoc, (r) => r['hasEvidence'] == true ? t.hrqHas : t.hrqNone),
                    Col('revision', (r) => r['revision'], numeric: true),
                  ],
                  actions: (r) => [
                    TextButton(onPressed: () => setState(() => _detail = '${r['employeeId']}'), child: Text(t.hrqDetail)),
                  ],
                ),
              ),
            ),
          if (_detail != null)
            Loader<Json>(
              deps: [_detail, _v],
              load: () => _api.disabilityDetail(_detail!),
              builder: (c, d, _) => _detailSection(c, d, canWrite),
            ),
        ],
      ),
    );
  }

  Widget _detailSection(BuildContext c, Json d, bool canWrite) {
    final p = asJson(d['profile']);
    final events = [for (final x in (p['events'] as List? ?? const [])) asJson(x)];
    final evidence = [for (final x in (d['evidence'] as List? ?? const [])) asJson(x)];
    final emp = '${p['employeeId']}';
    final registered = p['registered'] == true;
    final t = c.l10n;
    return Section(
      title: t.hrqDisDetailTitle('${p['empNo']}', '${p['maskedName'] ?? ''}'),
      actions: [
        if (canWrite && registered) TextButton(key: const ValueKey('disability-edit'), onPressed: () => _edit(p), child: Text(t.hrqEdit)),
        if (canWrite && registered) TextButton(key: const ValueKey('disability-end'), onPressed: () => _end(p), child: Text(t.hrqEnd)),
        TextButton(onPressed: () => setState(() => _detail = null), child: Text(t.commonClose)),
      ],
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        if (!registered)
          Text(t.hrqDisEmptySentence)
        else
          KvList({
            t.hrqSeverity: severityLabels['${p['severity']}'] ?? '${p['severity']}',
            t.hrqRecognizedPeriod: periodText(p),
            'revision': '${p['revision']}',
            t.hrqEvidenceDoc: p['evidenceId'] == null ? t.hrqNone : short(p['evidenceId'], 12),
          }),
        const SizedBox(height: 12),
        Text(t.hrqDisHistoryTitle, style: Theme.of(c).textTheme.titleSmall),
        DataTableView<Json>(
          rows: events,
          empty: t.hrqNoHistory,
          columns: [
            Col('revision', (e) => e['revision'], numeric: true),
            Col(t.hrqKind, (e) => disabilityEventLabels['${e['event']}'] ?? e['event']),
            Col(t.hrqSeverity, (e) => severityLabels['${e['severity']}'] ?? e['severity']),
            Col(t.hrqRecognizedPeriod, (e) => periodText(e)),
            Col(t.hrqReason, (e) => e['reason'] ?? ''),
            Col(t.hrqSource, (e) => inputSourceLabels['${e['source']}'] ?? e['source']),
            Col(t.hrqRecordedAt, (e) => e['recordedAt'], text: (e) => fmtDateTime(e['recordedAt'])),
          ],
        ),
        const SizedBox(height: 12),
        Text(t.hrqEvidenceDoc, style: Theme.of(c).textTheme.titleSmall),
        DataTableView<Json>(
          rows: evidence,
          empty: t.hrqDisNoEvidence,
          columns: [
            Col(t.hrqFile, (e) => e['fileName']),
            Col(t.hrqFormat, (e) => e['mimeType']),
            Col(t.hrqSizeBytes, (e) => e['sizeBytes'], numeric: true),
            Col(t.hrqUploadedAt, (e) => e['createdAt'], text: (e) => fmtDateTime(e['createdAt'])),
          ],
          actions: (e) => [
            TextButton(
              onPressed: () => downloadFrom(c, c.api.client, _api.evidencePath(emp, '${e['id']}'), 'evidence-${short(e['id'])}'),
              child: Text(t.hrqDownload),
            ),
          ],
        ),
      ]),
    );
  }

  List<FSpec> _profileFields(AppLocalizations t, {Json? p, bool withReason = false}) => [
        FSpec('severity', t.hrqSeverity, kind: FKind.select, options: severityLabels, initial: p?['severity']),
        FSpec('recognizedOn', t.hrqRecognizedOn, kind: FKind.date, required: true, initial: p?['recognizedOn']),
        FSpec('validTo', t.hrqValidToField, kind: FKind.date, initial: p?['validTo']),
        FSpec('attach', t.hrqAttachEvidence, kind: FKind.check),
        if (withReason) FSpec('reason', t.hrqEditReason, required: true),
      ];

  Future<String?> _maybeUpload(String emp, Map<String, dynamic> f) async {
    if (f['attach'] != true) return null;
    final t = context.l10n;
    final file = await widget.pickEvidence();
    if (file == null || !mounted) return null;
    final r = await act(context, () => _api.uploadEvidence(emp, file.$1, file.$2), ok: (_) => t.hrqEvidenceSaved);
    return r == null ? null : '${r['id']}';
  }

  Future<void> _register() async {
    final emps = await context.api.hrq.employees().catchError((_) => <Json>[]);
    if (!mounted) return;
    final t = context.l10n;
    final f = await formDialog(
      context,
      t.hrqDisRegisterTitle,
      [
        FSpec('employeeId', t.hrqEmployee, kind: FKind.select, options: {for (final e in emps) '${e['id']}': '${e['empNo']} ${e['name']}'}),
        ..._profileFields(t),
      ],
      submit: t.hrqRegister,
      note: t.hrqDisRegisterNote,
    );
    if (f == null || f['employeeId'] == null || !mounted) return;
    final emp = '${f['employeeId']}';
    final evidenceId = await _maybeUpload(emp, f);
    if (!mounted) return;
    await act(
      context,
      () => _api.registerDisability(emp, {
        'severity': f['severity'],
        'recognizedOn': f['recognizedOn'],
        'validTo': f['validTo'],
        'evidenceId': evidenceId,
      }),
      ok: (r) => t.hrqRegisteredRev('${r['revision']}'),
      then: () => setState(() {
        _detail = emp;
        _v++;
      }),
    );
  }

  Future<void> _edit(Json p) async {
    final emp = '${p['employeeId']}';
    final t = context.l10n;
    final f = await formDialog(context, t.hrqDisEditTitle, _profileFields(t, p: p, withReason: true),
        submit: t.hrqEdit, note: t.hrqDisEditNote);
    if (f == null || !mounted) return;
    final evidenceId = await _maybeUpload(emp, f);
    if (!mounted) return;
    await act(
      context,
      () => _api.updateDisability(emp, {
        'severity': f['severity'],
        'recognizedOn': f['recognizedOn'],
        'validTo': f['validTo'],
        'evidenceId': evidenceId,
        'reason': f['reason'],
        'revision': p['revision'],
      }),
      ok: (r) => t.hrqEditedRev('${r['revision']}'),
      then: _bump,
    );
  }

  Future<void> _end(Json p) async {
    final t = context.l10n;
    final f = await formDialog(
      context,
      t.hrqDisEndTitle,
      [FSpec('endOn', t.hrqDisEndOn, kind: FKind.date, required: true, initial: todayIso()), FSpec('reason', t.hrqEndReason, required: true)],
      submit: t.hrqEnd,
    );
    if (f == null || !mounted) return;
    await act(
      context,
      () => _api.endDisability('${p['employeeId']}', {'endOn': f['endOn'], 'reason': f['reason'], 'revision': p['revision']}),
      ok: (r) => t.hrqEndedRev('${r['revision']}'),
      then: _bump,
    );
  }
}
