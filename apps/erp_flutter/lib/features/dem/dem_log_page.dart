import 'dart:convert';

import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart' show newIdempotencyKey;
import '../../api/labels.dart';
import '../../api/module_apis.dart';
import '../../app/storage.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../admin/admin_pages.dart' show empName;
import 'dem_page.dart' show WpSelector;

/// 감리일지 초안(기기 저장). 통신이 끊겨도 저장 → 다시 연결되면 같은 clientOpId 로 재전송(서버는 한 번만 처리).
class LogDraft {
  LogDraft({required this.wpId, required this.date, required this.clientOpId, required this.body, this.state = 'DRAFT', this.attempts = 0, this.lastError});
  final String wpId, date, clientOpId;
  Json body;

  /// DRAFT(임시 저장) · PENDING_SEND(전송 대기)
  String state;
  int attempts;
  String? lastError;
  String get key => '$wpId.$date';
  Json toJson() => {'wpId': wpId, 'date': date, 'clientOpId': clientOpId, 'body': body, 'state': state, 'attempts': attempts, 'lastError': lastError};
  factory LogDraft.fromJson(Json j) => LogDraft(
        wpId: '${j['wpId']}', date: '${j['date']}', clientOpId: '${j['clientOpId']}', body: asJson(j['body']),
        state: '${j['state'] ?? 'DRAFT'}', attempts: (j['attempts'] as num?)?.toInt() ?? 0, lastError: j['lastError'] as String?,
      );
}

class DemDraftStore {
  DemDraftStore(this.store);
  final KeyValueStore store;
  static const k = 'atom-erp.dem.drafts.v1';

  Future<Map<String, LogDraft>> all() async {
    final s = await store.read(k);
    if (s == null) return {};
    try {
      return asJson(jsonDecode(s)).map((key, v) => MapEntry(key, LogDraft.fromJson(asJson(v))));
    } catch (_) {
      return {};
    }
  }

  Future<void> _write(Map<String, LogDraft> m) => store.write(k, jsonEncode(m.map((key, v) => MapEntry(key, v.toJson()))));

  Future<LogDraft> save(String wpId, String date, Json body, String state) async {
    final m = await all();
    final prev = m['$wpId.$date'];
    final d = LogDraft(wpId: wpId, date: date, clientOpId: prev?.clientOpId ?? newIdempotencyKey(), body: body, state: state, attempts: prev?.attempts ?? 0);
    m[d.key] = d;
    await _write(m);
    return d;
  }

  Future<void> put(LogDraft d) async {
    final m = await all();
    m[d.key] = d;
    await _write(m);
  }

  Future<void> remove(String key) async {
    final m = await all();
    m.remove(key);
    await _write(m);
  }

  /// 1건 전송: 네트워크 실패 → 전송 대기 유지, 성공 → 삭제, 4xx → 초안으로 되돌림
  Future<(bool ok, String msg)> send(DemApi api, LogDraft d) async {
    d.attempts++;
    try {
      final r = await api.upsertLog(d.wpId, d.date, {...d.body, 'clientOpId': d.clientOpId});
      await remove(d.key);
      final co = asList(r['correctiveOrders']);
      return (true, '${d.date} ${r['status']}${r['replayed'] == true ? ' (재전송 — 같은 응답)' : ''}${co.isEmpty ? '' : ' · 시정지시 ${co.map((c) => c['orderNo']).join(', ')}'}'
          '${r['amendmentPending'] == true ? ' · 잠긴 일지 — 정정 대기로 저장' : ''}');
    } on ProblemError catch (e) {
      d.lastError = e.toString();
      if (e.status == 0) {
        d.state = 'PENDING_SEND';
        await put(d);
        return (false, '오프라인 — 전송 대기로 남김');
      }
      d.state = 'DRAFT';
      await put(d);
      return (false, e.toString());
    }
  }
}

class DemLogWritePage extends StatefulWidget {
  const DemLogWritePage({super.key, this.initialWp, this.initialLog});
  final String? initialWp, initialLog;
  @override
  State<DemLogWritePage> createState() => _DemLogWritePageState();
}

class _DemLogWritePageState extends State<DemLogWritePage> {
  late String? _wp = widget.initialWp;
  late String? _log = widget.initialLog;
  String _date = todayIso();
  String _phase = 'TEMPORARY';
  final _progress = TextEditingController(), _workers = TextEditingController(), _remarks = TextEditingController();
  final _results = <String, Json>{};
  int _v = 0;
  late final DemDraftStore _drafts = DemDraftStore(PrefsStore());
  void _bump() => setState(() => _v++);

  @override
  void dispose() {
    _progress.dispose();
    _workers.dispose();
    _remarks.dispose();
    super.dispose();
  }

  Json _body(Json template, {required bool submit}) => {
        'phaseCode': _phase,
        'progressPct': num.tryParse(_progress.text),
        'workersCount': int.tryParse(_workers.text),
        'remarks': _remarks.text.trim().isEmpty ? null : _remarks.text.trim(),
        'checklist': [
          for (final it in asList(template['items']))
            if (_results['${it['id']}'] != null) {'templateItemId': it['id'], ..._results['${it['id']}']!},
        ],
        'deviceSignedAt': DateTime.now().toUtc().toIso8601String(),
        'submit': submit,
      };

  Future<void> _sendPending() async {
    final m = ScaffoldMessenger.of(context);
    final api = context.api.dem;
    final all = await _drafts.all();
    var ok = 0;
    for (final d in all.values.where((d) => d.state == 'PENDING_SEND')) {
      final (s, _) = await _drafts.send(api, d);
      if (s) ok++;
    }
    m.showSnackBar(SnackBar(content: Text('전송 대기분 처리 — 성공 $ok건')));
    _bump();
  }

  @override
  Widget build(BuildContext context) => Loader<List<Json>>(
        load: () => context.api.dem.projects(),
        builder: (context, projects, _) {
          final sup = [
            for (final p in projects) {...p, 'workPackages': asList(p['workPackages']).where((w) => '${w['packageType']}'.endsWith('SUPERVISION')).toList()}
          ];
          final wps = [for (final p in sup) ...asList(p['workPackages'])];
          final wp = _wp ?? (wps.isEmpty ? null : '${wps.first['id']}');
          return PageScaffold(title: '감리일지 작성 · 정정', actions: [
            OutlinedButton(onPressed: _sendPending, child: const Text('전송 대기분 지금 보내기')),
          ], children: [
            Section(title: '감리 작업 패키지', child: WpSelector(projects: sup, value: wp, onChanged: (v) => setState(() { _wp = v; _log = null; }))),
            if (wp != null) ...[
              _writer(context, wp),
              _draftTable(context),
              _logs(context, wp),
              if (_log != null) _correction(context, _log!),
            ],
          ]);
        },
      );

  Widget _writer(BuildContext context, String wp) => Section(
        title: '일지 작성',
        child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          Wrap(spacing: 12, runSpacing: 8, children: [
            SizedBox(
              width: 150,
              child: TextFormField(
                initialValue: _date,
                decoration: const InputDecoration(isDense: true, labelText: '일자'),
                onFieldSubmitted: (v) => setState(() => _date = v.trim()),
              ),
            ),
            SizedBox(
              width: 200,
              child: DropdownButtonFormField<String>(
                initialValue: _phase,
                isExpanded: true, // 글자 200 % 에서 넘치지 않게(WCAG 1.4.4)
                decoration: const InputDecoration(isDense: true, labelText: '공정'),
                items: [for (final e in demPhaseLabel.entries) DropdownMenuItem(value: e.key, child: Text(e.value))],
                onChanged: (v) => setState(() {
                  _phase = v ?? _phase;
                  _results.clear();
                }),
              ),
            ),
            SizedBox(width: 120, child: TextField(controller: _progress, decoration: const InputDecoration(isDense: true, labelText: '공정률(%)'))),
            SizedBox(width: 120, child: TextField(controller: _workers, decoration: const InputDecoration(isDense: true, labelText: '작업 인원'))),
          ]),
          const SizedBox(height: 8),
          TextField(controller: _remarks, maxLines: 2, decoration: const InputDecoration(labelText: '특기 사항')),
          const SizedBox(height: 8),
          Loader<Json>(
            deps: [_phase, _date],
            load: () => context.api.dem.template(_phase, _date),
            builder: (context, t, _) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Text('점검표 ${t['phaseCode']} v${t['versionNo']} (${t['effectiveFrom']} 시행)${t['example'] == true ? ' — ⚠️ 예시 항목' : ''}', style: Theme.of(context).textTheme.labelMedium),
              DataTableView<Json>(searchable: false, rows: asList(t['items']), columns: [
                jc('#', 'seq', numeric: true),
                Col('항목', (it) => '${it['title']}${it['photoRequired'] == true ? ' (사진 필수)' : ''}'),
                Col('결과', (it) => _results['${it['id']}']?['result'], cell: (it) => DropdownButton<String>(
                      value: _results['${it['id']}']?['result'] as String?,
                      hint: const Text('—'),
                      isDense: true,
                      items: const [DropdownMenuItem(value: 'PASS', child: Text('적합')), DropdownMenuItem(value: 'FAIL', child: Text('부적합')), DropdownMenuItem(value: 'NA', child: Text('해당 없음'))],
                      onChanged: (v) => setState(() => _results['${it['id']}'] = {'result': v, if (v == 'FAIL') 'severity': it['defaultSeverity'] ?? 'MEDIUM'}),
                    )),
                Col('부적합 심각도', (it) => _results['${it['id']}']?['severity'], cell: (it) => _results['${it['id']}']?['result'] != 'FAIL'
                    ? const Text('')
                    : DropdownButton<String>(
                        value: _results['${it['id']}']!['severity'] as String?,
                        isDense: true,
                        items: [for (final s in ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL']) DropdownMenuItem(value: s, child: Text(s))],
                        onChanged: (v) => setState(() => _results['${it['id']}']!['severity'] = v),
                      )),
              ]),
              const SizedBox(height: 8),
              Wrap(spacing: 8, children: [
                OutlinedButton(
                  onPressed: () async {
                    final m = ScaffoldMessenger.of(context);
                    final d = await _drafts.save(wp, _date, _body(t, submit: false), 'DRAFT');
                    m.showSnackBar(SnackBar(content: Text('이 기기에 임시 저장 — 작업 ID ${short(d.clientOpId)}')));
                    _bump();
                  },
                  child: const Text('이 기기에 임시 저장'),
                ),
                FilledButton(
                  onPressed: () async {
                    final m = ScaffoldMessenger.of(context);
                    final api = context.api.dem;
                    final d = await _drafts.save(wp, _date, _body(t, submit: true), 'PENDING_SEND');
                    final (_, msg) = await _drafts.send(api, d);
                    m.showSnackBar(SnackBar(content: Text(msg)));
                    _bump();
                  },
                  child: const Text('제출(서버 전송)'),
                ),
              ]),
            ]),
          ),
        ]),
      );

  Widget _draftTable(BuildContext context) => Loader<Map<String, LogDraft>>(
        deps: [_v],
        load: () => _drafts.all(),
        builder: (context, m, _) => Section(
          title: '이 기기의 초안 · 전송 대기 (${m.length})',
          child: DataTableView<LogDraft>(searchable: false, rows: m.values.toList(), empty: '없음', columns: [
            Col('일자', (d) => d.date),
            Col('상태', (d) => d.state, cell: (d) => StatusBadge(d.state == 'PENDING_SEND' ? '전송 대기' : '임시 저장됨', tone: d.state == 'PENDING_SEND' ? Tone.warn : Tone.info)),
            Col('작업 ID(clientOpId)', (d) => d.clientOpId),
            Col('시도', (d) => d.attempts, numeric: true),
            Col('마지막 오류', (d) => d.lastError ?? ''),
          ], actions: (d) => [
            TextButton(
              onPressed: () async {
                final msgr = ScaffoldMessenger.of(context);
                final (_, msg) = await _drafts.send(context.api.dem, d);
                msgr.showSnackBar(SnackBar(content: Text(msg)));
                _bump();
              },
              child: const Text('보내기'),
            ),
            TextButton(onPressed: () async {
              await _drafts.remove(d.key);
              _bump();
            }, child: const Text('지우기')),
          ]),
        ),
      );

  Widget _logs(BuildContext context, String wp) => Loader<List<Json>>(
        deps: [wp, _v],
        load: () => context.api.dem.dailyLogs(wp),
        builder: (context, rows, _) => Section(
          title: '일지 목록',
          child: DataTableView<Json>(rows: rows, onTap: (l) => setState(() => _log = '${l['id']}'), columns: [
            jc('일자', 'logDate'),
            jc('공정', 'phaseCode', fmt: (v) => lbl(demPhaseLabel, v)),
            Col('작성자', (l) => empName(l['authorId'])),
            Col('상태', (l) => l['status'], cell: (l) => StatusBadge('${l['status']}', tone: l['status'] == 'LOCKED' ? Tone.ok : Tone.info)),
            Col('정정', (l) => l['pendingAmendments'], text: (l) => '${l['amendments'] ?? 0} (대기 ${l['pendingAmendments'] ?? 0})'),
          ]),
        ),
      );

  Widget _correction(BuildContext context, String logId) => Loader<Json>(
        deps: [logId, _v],
        load: () => context.api.dem.dailyLog(logId),
        builder: (context, d, _) => Section(
          title: '정정 — ${d['logDate']} (${d['status']})',
          actions: [
            OutlinedButton(
              key: const ValueKey('correction-request'),
              onPressed: () async {
                final f = await formDialog(context, '정정 요청', [
                  const FSpec('fieldPath', '항목', kind: FKind.select, options: demAmendableFields),
                  const FSpec('value', '새 값', required: true),
                  const FSpec('reason', '사유', required: true),
                ], note: '잠긴 일지는 원문을 바꾸지 않고 정정 대기로 남습니다. 요청자 본인은 승인할 수 없습니다.', submit: '정정 요청');
                if (f == null || !context.mounted) return;
                final field = f['fieldPath'] as String;
                final v = f['value'] as String;
                await act(context, () => context.api.dem.requestCorrection(logId, {
                      'fieldPath': field,
                      'newValue': field == 'progressPct' || field == 'workersCount' ? num.tryParse(v) : v,
                      'reason': f['reason'],
                    }, idempotencyKey: newIdempotencyKey()), ok: (_) => '정정 요청 등록', then: _bump);
              },
              child: const Text('정정 요청'),
            ),
          ],
          child: DataTableView<Json>(searchable: false, rows: asList(d['amendments']), empty: '정정 없음', columns: [
            jc('항목', 'fieldPath', fmt: (v) => lbl(demAmendableFields, v)),
            Col('새 값', (a) => jsonEncode(a['newValue'])),
            jc('사유', 'reason'),
            Col('상태', (a) => a['status'], cell: (a) => StatusBadge(lbl(demAmendmentStatus, a['status']), tone: a['status'] == 'PENDING' ? Tone.warn : Tone.ok)),
            Col('요청자', (a) => empName(a['amendedBy'])),
            jc('시각', 'amendedAt', fmt: fmtDateTime),
          ], actions: (a) => [
            if (a['status'] == 'PENDING' && a['amendedBy'] != context.me && context.hasRole(['PM'])) ...[
              if (a['fieldPath'] != r'$')
                TextButton(onPressed: () => act(context, () => context.api.dem.decideCorrection(logId, '${a['id']}', 'approve'), ok: (_) => '정정 승인', then: _bump), child: const Text('승인')),
              TextButton(onPressed: () => act(context, () => context.api.dem.decideCorrection(logId, '${a['id']}', 'reject'), ok: (_) => '정정 반려', then: _bump), child: const Text('반려')),
            ],
          ]),
        ),
      );
}
