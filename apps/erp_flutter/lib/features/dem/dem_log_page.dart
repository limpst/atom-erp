import 'dart:async';
import 'dart:convert';

import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart' show newIdempotencyKey;
import '../../api/labels.dart';
import '../../api/module_apis.dart';
import '../../app/storage.dart';
import '../../l10n/l10n.dart';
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
      final t = AppLocale.strings;
      return (true, '${d.date} ${r['status']}${r['replayed'] == true ? t.demSendReplayedSuffix : ''}${co.isEmpty ? '' : t.demSendCorrectiveSuffix(co.map((c) => c['orderNo']).join(', '))}'
          '${r['amendmentPending'] == true ? t.demSendAmendmentSuffix : ''}');
    } on ProblemError catch (e) {
      d.lastError = e.toString();
      if (e.status == 0) {
        d.state = 'PENDING_SEND';
        await put(d);
        return (false, AppLocale.strings.demSendOffline);
      }
      d.state = 'DRAFT';
      await put(d);
      return (false, e.toString());
    }
  }
}

/// 전송 대기(PENDING_SEND) 초안을 같은 clientOpId 로 모두 다시 보낸다. 돌려주는 값 = 보낸 건수(erp-web `online` 이벤트 재전송과 같음).
Future<int> resendPendingDrafts(DemDraftStore drafts, DemApi api) async {
  var ok = 0;
  for (final d in (await drafts.all()).values.where((d) => d.state == 'PENDING_SEND')) {
    final (s, _) = await drafts.send(api, d);
    if (s) ok++;
  }
  return ok;
}

/// 정정 결정 가능 여부(4-eyes): 대기 중 · 요청자 아님 · 일지 작성자 아님 · PM 또는 EXEC
bool canDecideCorrection(Json amendment, Json log, String me, bool pmOrExec) =>
    amendment['status'] == 'PENDING' && pmOrExec && me.isNotEmpty && amendment['amendedBy'] != me && log['authorId'] != me;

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
  final _note = TextEditingController();
  Timer? _resendTimer;
  AppLifecycleListener? _life;
  bool _resending = false;
  void _bump() => setState(() => _v++);

  @override
  void initState() {
    super.initState();
    // 다시 연결되면 자동 재전송: 앱이 다시 앞으로 올 때 + 30초마다(전송 대기 초안이 있을 때만 서버를 부른다)
    _life = AppLifecycleListener(onResume: _autoResend);
    _resendTimer = Timer.periodic(const Duration(seconds: 30), (_) => _autoResend());
  }

  Future<void> _autoResend() async {
    if (_resending || !mounted) return;
    _resending = true;
    try {
      final m = ScaffoldMessenger.maybeOf(context);
      final api = context.api.dem;
      final tr = t;
      final n = await resendPendingDrafts(_drafts, api);
      if (n > 0 && mounted) {
        m?.showSnackBar(SnackBar(content: Text(tr.aiDemAutoResent('$n'))));
        _bump();
      }
    } catch (_) {
      // 기기 저장소 · 네트워크 오류는 다음 기회에 다시 시도한다
    } finally {
      _resending = false;
    }
  }
  /// 현재 화면 언어 문자열. 요청이 끝난 뒤(화면을 떠난 뒤) 불려도 안전하게 전역 값으로 대신한다.
  AppLocalizations get t => mounted ? context.l10n : AppLocale.strings;

  @override
  void dispose() {
    _progress.dispose();
    _workers.dispose();
    _remarks.dispose();
    _note.dispose();
    _resendTimer?.cancel();
    _life?.dispose();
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
    final tr = t;
    final ok = await resendPendingDrafts(_drafts, api);
    m.showSnackBar(SnackBar(content: Text(tr.demSendPendingDone('$ok'))));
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
          return PageScaffold(title: t.demLogPageTitle, actions: [
            OutlinedButton(onPressed: _sendPending, child: Text(t.demSendPendingNow)),
          ], children: [
            Section(title: t.demSupervisionWorkPackage, child: WpSelector(projects: sup, value: wp, onChanged: (v) => setState(() { _wp = v; _log = null; }))),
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
        title: t.demWriteLog,
        child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          Wrap(spacing: 12, runSpacing: 8, children: [
            SizedBox(
              width: 150,
              child: TextFormField(
                initialValue: _date,
                decoration: InputDecoration(isDense: true, labelText: t.demColDate),
                onFieldSubmitted: (v) => setState(() => _date = v.trim()),
              ),
            ),
            SizedBox(
              width: 200,
              child: DropdownButtonFormField<String>(
                initialValue: _phase,
                isExpanded: true, // 글자 200 % 에서 넘치지 않게(WCAG 1.4.4)
                decoration: InputDecoration(isDense: true, labelText: t.demColPhase),
                items: [for (final e in demPhaseLabel.entries) DropdownMenuItem(value: e.key, child: Text(e.value))],
                onChanged: (v) => setState(() {
                  _phase = v ?? _phase;
                  _results.clear();
                }),
              ),
            ),
            SizedBox(width: 120, child: TextField(controller: _progress, decoration: InputDecoration(isDense: true, labelText: t.demProgressPct))),
            SizedBox(width: 120, child: TextField(controller: _workers, decoration: InputDecoration(isDense: true, labelText: t.demWorkers))),
          ]),
          const SizedBox(height: 8),
          TextField(controller: _remarks, maxLines: 2, decoration: InputDecoration(labelText: t.demRemarks)),
          const SizedBox(height: 8),
          Loader<Json>(
            deps: [_phase, _date],
            load: () => context.api.dem.template(_phase, _date),
            builder: (context, tpl, _) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Text('${t.demChecklistHeader('${tpl['phaseCode']}', '${tpl['versionNo']}', '${tpl['effectiveFrom']}')}${tpl['example'] == true ? t.demChecklistExampleSuffix : ''}', style: Theme.of(context).textTheme.labelMedium),
              DataTableView<Json>(searchable: false, rows: asList(tpl['items']), columns: [
                jc('#', 'seq', numeric: true),
                Col(t.demColItem, (it) => '${it['title']}${it['photoRequired'] == true ? t.demPhotoRequiredSuffix : ''}'),
                Col(t.demColResult, (it) => _results['${it['id']}']?['result'], cell: (it) => DropdownButton<String>(
                      value: _results['${it['id']}']?['result'] as String?,
                      hint: const Text('—'),
                      isDense: true,
                      items: [DropdownMenuItem(value: 'PASS', child: Text(t.demResultPass)), DropdownMenuItem(value: 'FAIL', child: Text(t.demResultFail)), DropdownMenuItem(value: 'NA', child: Text(t.demResultNa))],
                      onChanged: (v) => setState(() => _results['${it['id']}'] = {'result': v, if (v == 'FAIL') 'severity': it['defaultSeverity'] ?? 'MEDIUM'}),
                    )),
                Col(t.demColSeverity, (it) => _results['${it['id']}']?['severity'], cell: (it) => _results['${it['id']}']?['result'] != 'FAIL'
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
                    final tr = t;
                    final d = await _drafts.save(wp, _date, _body(tpl, submit: false), 'DRAFT');
                    m.showSnackBar(SnackBar(content: Text(tr.demSavedLocally(short(d.clientOpId)))));
                    _bump();
                  },
                  child: Text(t.demSaveLocally),
                ),
                FilledButton(
                  onPressed: () async {
                    final m = ScaffoldMessenger.of(context);
                    final api = context.api.dem;
                    final d = await _drafts.save(wp, _date, _body(tpl, submit: true), 'PENDING_SEND');
                    final (_, msg) = await _drafts.send(api, d);
                    m.showSnackBar(SnackBar(content: Text(msg)));
                    _bump();
                  },
                  child: Text(t.demSubmitToServer),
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
          title: t.demDraftsTitle('${m.length}'),
          child: DataTableView<LogDraft>(searchable: false, rows: m.values.toList(), empty: t.demNone, columns: [
            Col(t.demColDate, (d) => d.date),
            Col(t.demStatus, (d) => d.state, cell: (d) => StatusBadge(d.state == 'PENDING_SEND' ? t.demPendingSend : t.demDraftSaved, tone: d.state == 'PENDING_SEND' ? Tone.warn : Tone.info)),
            Col(t.demColClientOpId, (d) => d.clientOpId),
            Col(t.demColAttempts, (d) => d.attempts, numeric: true),
            Col(t.demColLastError, (d) => d.lastError ?? ''),
          ], actions: (d) => [
            TextButton(
              onPressed: () async {
                final msgr = ScaffoldMessenger.of(context);
                final (_, msg) = await _drafts.send(context.api.dem, d);
                msgr.showSnackBar(SnackBar(content: Text(msg)));
                _bump();
              },
              child: Text(t.demSend),
            ),
            TextButton(onPressed: () async {
              await _drafts.remove(d.key);
              _bump();
            }, child: Text(t.demDelete)),
          ]),
        ),
      );

  Widget _logs(BuildContext context, String wp) => Loader<List<Json>>(
        deps: [wp, _v],
        load: () => context.api.dem.dailyLogs(wp),
        builder: (context, rows, _) => Section(
          title: t.demLogList,
          child: DataTableView<Json>(rows: rows, onTap: (l) => setState(() => _log = '${l['id']}'), columns: [
            jc(t.demColDate, 'logDate'),
            jc(t.demColPhase, 'phaseCode', fmt: (v) => lbl(demPhaseLabel, v)),
            Col(t.demColAuthor, (l) => empName(l['authorId'])),
            Col(t.demStatus, (l) => l['status'], cell: (l) => StatusBadge('${l['status']}', tone: l['status'] == 'LOCKED' ? Tone.ok : Tone.info)),
            Col(t.demColAmendments, (l) => l['pendingAmendments'], text: (l) => t.demAmendmentCount('${l['amendments'] ?? 0}', '${l['pendingAmendments'] ?? 0}')),
          ]),
        ),
      );

  Widget _correction(BuildContext context, String logId) => Loader<Json>(
        deps: [logId, _v],
        load: () => context.api.dem.dailyLog(logId),
        builder: (context, d, _) => Section(
          title: t.demCorrectionTitle('${d['logDate']}', '${d['status']}'),
          actions: [
            // 정정 요청: 잠긴(LOCKED) 일지에 PM · ENG 만(erp-web 과 같음)
            if (d['status'] == 'LOCKED' && context.hasRole(['PM', 'ENG']))
            OutlinedButton(
              key: const ValueKey('correction-request'),
              onPressed: () async {
                final f = await formDialog(context, t.demRequestCorrection, [
                  FSpec('fieldPath', t.demColItem, kind: FKind.select, options: demAmendableFields),
                  FSpec('value', t.demNewValue, required: true),
                  FSpec('reason', t.demReason, required: true),
                ], note: t.demCorrectionNote, submit: t.demRequestCorrection);
                if (f == null || !context.mounted) return;
                final field = f['fieldPath'] as String;
                final v = f['value'] as String;
                await act(context, () => context.api.dem.requestCorrection(logId, {
                      'fieldPath': field,
                      'newValue': field == 'progressPct' || field == 'workersCount' ? num.tryParse(v) : v,
                      'reason': f['reason'],
                    }, idempotencyKey: newIdempotencyKey()), ok: (_) => t.demCorrectionRequested, then: _bump);
              },
              child: Text(t.demRequestCorrection),
            ),
          ],
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          DataTableView<Json>(searchable: false, rows: asList(d['amendments']), empty: t.demNoCorrections, columns: [
            jc(t.demColItem, 'fieldPath', fmt: (v) => lbl(demAmendableFields, v)),
            Col(t.demNewValue, (a) => jsonEncode(a['newValue'])),
            jc(t.demReason, 'reason'),
            Col(t.demStatus, (a) => a['status'], cell: (a) => StatusBadge(lbl(demAmendmentStatus, a['status']), tone: a['status'] == 'PENDING' ? Tone.warn : Tone.ok)),
            Col(t.demColRequester, (a) => empName(a['amendedBy'])),
            jc(t.demColTime, 'amendedAt', fmt: fmtDateTime),
          ], actions: (a) => [
            // 4-eyes: 요청자 · 일지 작성자는 결정하지 않는다. 결정 = PM · EXEC. 반려는 결정 메모 필수. 늦은 동기화 초안($)은 반려만.
            if (canDecideCorrection(a, d, context.me, context.hasRole(['PM', 'EXEC']))) ...[
              if (a['fieldPath'] != r'$')
                TextButton(
                    key: ValueKey('amend-approve-${a['id']}'),
                    onPressed: () => act(context, () => context.api.dem.decideCorrection(logId, '${a['id']}', 'approve', note: _note.text.trim()),
                        ok: (_) => t.demCorrectionApproved, then: _bump),
                    child: Text(t.demApprove)),
              ValueListenableBuilder<TextEditingValue>(
                valueListenable: _note,
                builder: (context, v, _) => Tooltip(
                  message: v.text.trim().isEmpty ? t.aiDemRejectNeedsNote : '',
                  child: TextButton(
                      key: ValueKey('amend-reject-${a['id']}'),
                      onPressed: v.text.trim().isEmpty
                          ? null
                          : () => act(context, () => context.api.dem.decideCorrection(logId, '${a['id']}', 'reject', note: v.text.trim()),
                              ok: (_) => t.demCorrectionRejected, then: () {
                                _note.clear();
                                _bump();
                              }),
                      child: Text(t.demReject)),
                ),
              ),
            ] else if (a['status'] == 'PENDING' && a['amendedBy'] == context.me)
              Text(t.aiDemOwnRequest, key: ValueKey('amend-own-${a['id']}'))
            else if (a['status'] == 'PENDING' && d['authorId'] == context.me && context.hasRole(['PM', 'EXEC']))
              Text(t.aiDemOwnLog),
          ]),
          if (asList(d['amendments']).any((a) => a['status'] == 'PENDING') && context.hasRole(['PM', 'EXEC']))
            Padding(
              padding: const EdgeInsets.only(top: 8),
              child: TextField(key: const ValueKey('amend-note'), controller: _note, decoration: InputDecoration(isDense: true, labelText: t.aiDemDecisionNote)),
            ),
          ]),
        ),
      );
}
