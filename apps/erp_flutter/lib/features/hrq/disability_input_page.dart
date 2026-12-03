import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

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
    return RoleGate(
      roles: const ['ADMIN', 'AUDITOR'],
      what: '장애 정보',
      child: PageScaffold(
        title: '장애 정보 입력',
        actions: [
          TextButton(onPressed: () => context.go('/hrq/standard-workplace'), child: const Text('표준사업장 지표로')),
          if (canWrite) TextButton(onPressed: () => context.go('/hrq/imports?kind=DISABILITY'), child: const Text('CSV 일괄 업로드')),
          if (canWrite) FilledButton(key: const ValueKey('disability-register'), onPressed: _register, child: const Text('새로 등록')),
        ],
        children: [
          const Banner2(
            '장애 정보는 민감정보입니다. 장애 정도는 암호화해 저장하고, 목록에는 보이지 않습니다. '
            '목록 · 상세 · 근거 문서를 열 때마다 조회 기록(감사 로그)이 남습니다.',
            tone: Tone.info,
          ),
          if (!_opened)
            Section(
              title: '등록된 사람',
              child: Align(
                alignment: Alignment.centerLeft,
                child: OutlinedButton(
                  key: const ValueKey('disability-open-list'),
                  onPressed: () async {
                    if (!await confirm(context, '장애 정보 목록을 엽니다. 조회 기록이 남습니다. 열까요?', ok: '열기')) return;
                    if (mounted) setState(() => _opened = true);
                  },
                  child: const Text('목록 열기(조회 기록 남음)'),
                ),
              ),
            )
          else
            Loader<List<Json>>(
              deps: [_v],
              load: () => _api.disabilityList(),
              builder: (c, rows, _) => Section(
                title: '등록된 사람 ${rows.length}명',
                child: DataTableView<Json>(
                  rows: rows,
                  empty: '등록된 장애 정보가 없습니다',
                  columns: [
                    Col('사번', (r) => r['empNo']),
                    Col('이름(가림)', (r) => r['maskedName']),
                    Col('인정 시작', (r) => r['recognizedOn']),
                    Col('인정 끝', (r) => r['validTo'] ?? ''),
                    Col('상태', (r) => r['active'] == true ? '유효' : '종료 · 시작 전',
                        cell: (r) => StatusBadge(r['active'] == true ? '유효' : '종료 · 시작 전', tone: r['active'] == true ? Tone.ok : Tone.none)),
                    Col('근거 문서', (r) => r['hasEvidence'] == true ? '있음' : '없음'),
                    Col('revision', (r) => r['revision'], numeric: true),
                  ],
                  actions: (r) => [
                    TextButton(onPressed: () => setState(() => _detail = '${r['employeeId']}'), child: const Text('상세')),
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
    return Section(
      title: '${p['empNo']} ${p['maskedName'] ?? ''} 장애 정보(조회 기록됨)',
      actions: [
        if (canWrite && registered) TextButton(key: const ValueKey('disability-edit'), onPressed: () => _edit(p), child: const Text('수정')),
        if (canWrite && registered) TextButton(key: const ValueKey('disability-end'), onPressed: () => _end(p), child: const Text('종료')),
        TextButton(onPressed: () => setState(() => _detail = null), child: const Text('닫기')),
      ],
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        if (!registered)
          const Text('등록된 장애 정보가 없습니다.')
        else
          KvList({
            '장애 정도': severityLabels['${p['severity']}'] ?? '${p['severity']}',
            '인정 기간': periodText(p),
            'revision': '${p['revision']}',
            '근거 문서': p['evidenceId'] == null ? '없음' : short(p['evidenceId'], 12),
          }),
        const SizedBox(height: 12),
        Text('이력(덮어쓰지 않고 쌓임)', style: Theme.of(c).textTheme.titleSmall),
        DataTableView<Json>(
          rows: events,
          empty: '이력 없음',
          columns: [
            Col('revision', (e) => e['revision'], numeric: true),
            Col('구분', (e) => disabilityEventLabels['${e['event']}'] ?? e['event']),
            Col('장애 정도', (e) => severityLabels['${e['severity']}'] ?? e['severity']),
            Col('인정 기간', (e) => periodText(e)),
            Col('사유', (e) => e['reason'] ?? ''),
            Col('출처', (e) => inputSourceLabels['${e['source']}'] ?? e['source']),
            Col('기록 시각', (e) => e['recordedAt'], text: (e) => fmtDateTime(e['recordedAt'])),
          ],
        ),
        const SizedBox(height: 12),
        Text('근거 문서', style: Theme.of(c).textTheme.titleSmall),
        DataTableView<Json>(
          rows: evidence,
          empty: '올린 근거 문서가 없습니다',
          columns: [
            Col('파일', (e) => e['fileName']),
            Col('형식', (e) => e['mimeType']),
            Col('크기(byte)', (e) => e['sizeBytes'], numeric: true),
            Col('올린 시각', (e) => e['createdAt'], text: (e) => fmtDateTime(e['createdAt'])),
          ],
          actions: (e) => [
            TextButton(
              onPressed: () => downloadFrom(c, c.api.client, _api.evidencePath(emp, '${e['id']}'), 'evidence-${short(e['id'])}'),
              child: const Text('받기'),
            ),
          ],
        ),
      ]),
    );
  }

  List<FSpec> _profileFields({Json? p, bool withReason = false}) => [
        FSpec('severity', '장애 정도', kind: FKind.select, options: severityLabels, initial: p?['severity']),
        FSpec('recognizedOn', '인정 시작일', kind: FKind.date, required: true, initial: p?['recognizedOn']),
        FSpec('validTo', '인정 끝(없으면 빈칸)', kind: FKind.date, initial: p?['validTo']),
        const FSpec('attach', '근거 문서 파일도 올리기(PDF · PNG · JPEG, 5 MB 이하)', kind: FKind.check),
        if (withReason) const FSpec('reason', '수정 사유', required: true),
      ];

  Future<String?> _maybeUpload(String emp, Map<String, dynamic> f) async {
    if (f['attach'] != true) return null;
    final file = await widget.pickEvidence();
    if (file == null || !mounted) return null;
    final r = await act(context, () => _api.uploadEvidence(emp, file.$1, file.$2), ok: (_) => '근거 문서 저장(암호화)');
    return r == null ? null : '${r['id']}';
  }

  Future<void> _register() async {
    final emps = await context.api.hrq.employees().catchError((_) => <Json>[]);
    if (!mounted) return;
    final f = await formDialog(
      context,
      '장애 정보 등록',
      [
        FSpec('employeeId', '직원', kind: FKind.select, options: {for (final e in emps) '${e['id']}': '${e['empNo']} ${e['name']}'}),
        ..._profileFields(),
      ],
      submit: '등록',
      note: '장애 정도는 암호화해 저장합니다. 등록 뒤 고치면 이력이 남습니다.',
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
      ok: (r) => '등록(revision ${r['revision']})',
      then: () => setState(() {
        _detail = emp;
        _v++;
      }),
    );
  }

  Future<void> _edit(Json p) async {
    final emp = '${p['employeeId']}';
    final f = await formDialog(context, '장애 정보 수정', _profileFields(p: p, withReason: true),
        submit: '수정', note: '지금 값은 이력에 남고 새 revision 이 생깁니다.');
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
      ok: (r) => '수정(revision ${r['revision']})',
      then: _bump,
    );
  }

  Future<void> _end(Json p) async {
    final f = await formDialog(
      context,
      '장애 인정 종료',
      [FSpec('endOn', '종료일(이날까지 장애인으로 셈)', kind: FKind.date, required: true, initial: todayIso()), const FSpec('reason', '종료 사유', required: true)],
      submit: '종료',
    );
    if (f == null || !mounted) return;
    await act(
      context,
      () => _api.endDisability('${p['employeeId']}', {'endOn': f['endOn'], 'reason': f['reason'], 'revision': p['revision']}),
      ok: (r) => '종료(revision ${r['revision']})',
      then: _bump,
    );
  }
}
