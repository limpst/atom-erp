import 'dart:typed_data';

import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:image_picker/image_picker.dart';
import 'package:material_ui/material_ui.dart';

import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/download.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import '../crack_review/crack_review_api.dart';
import '../crack_review/crack_review_page.dart' show PhotoCrackReview;
import 'drone_api.dart';
import 'drone_logic.dart';

/// 파일 고르기 — web 은 파일 선택, Android 는 갤러리(영상). 화면 시험은 가짜 함수를 넘긴다.
typedef FileChooser = Future<(String, Uint8List)?> Function({required bool video});

Future<(String, Uint8List)?> chooseFile({required bool video}) async {
  final f = await pickFile(accept: video ? 'video/mp4,video/quicktime,.mp4,.mov' : flightLogAccept);
  if (f != null || kIsWeb) return f;
  final x = video ? await ImagePicker().pickVideo(source: ImageSource.gallery) : await ImagePicker().pickImage(source: ImageSource.gallery);
  return x == null ? null : (x.name, await x.readAsBytes());
}

// ================================================================== 비행계획 목록 · 등록

class DronePlansPage extends StatefulWidget {
  const DronePlansPage({super.key, this.initialProject});
  final String? initialProject;
  @override
  State<DronePlansPage> createState() => _DronePlansPageState();
}

class _DronePlansPageState extends State<DronePlansPage> {
  String? _project;
  int _v = 0;

  DroneApi get _api => DroneApi(context.api.client);

  @override
  void initState() {
    super.initState();
    _project = widget.initialProject;
  }

  Future<void> _create() async {
    final project = _project;
    if (project == null) return;
    final drones = await _api.drones().catchError((_) => <Json>[]);
    final res = await _api.c.list('/eqp/reservations', {'projectId': project}).catchError((_) => <Json>[]);
    if (!mounted) return;
    final t = context.l10n;
    if (drones.isEmpty) {
      ScaffoldMessenger.maybeOf(context)?.showSnackBar(SnackBar(content: Text(t.droneNoDrones)));
      return;
    }
    final droneIds = {for (final d in drones) '${d['id']}'};
    final f = await formDialog(context, t.droneCreatePlan, [
      FSpec('equipmentId', t.droneAircraft, kind: FKind.select, options: {for (final d in drones) '${d['id']}': '${d['code']} · ${d['model'] ?? ''}'}),
      FSpec('siteName', t.droneSite, required: true),
      FSpec('facilityName', t.droneFacility),
      FSpec('purpose', t.dronePurpose),
      FSpec('date', t.droneFlightDate, kind: FKind.date, required: true, initial: todayIso()),
      FSpec('from', t.droneStartHhmm, required: true, initial: '10:00'),
      FSpec('to', t.droneEndHhmm, required: true, initial: '10:40'),
      FSpec('maxAltM', t.droneMaxAltM, kind: FKind.number, required: true, initial: 60),
      FSpec('area', t.droneArea, kind: FKind.multiline, required: true,
          initial: '127.000,37.500; 127.010,37.500; 127.010,37.510; 127.000,37.510'),
      FSpec('reservationId', t.droneReservationLink, kind: FKind.select, initial: '', options: {
        '': t.droneNotLinked,
        for (final r in res.where((r) => droneIds.contains('${r['equipment_id']}')))
          '${r['id']}': '${r['from_date']} ~ ${r['to_date']} · ${r['status']}',
      }),
    ], submit: t.droneRegister, note: t.droneCreateNote);
    if (f == null || !mounted) return;
    final from = kstToUtcIso(f['date'] as String?, f['from'] as String?);
    final to = kstToUtcIso(f['date'] as String?, f['to'] as String?);
    final area = parsePoints(f['area'] as String?, min: 3);
    if (from == null || to == null || area == null) {
      ScaffoldMessenger.maybeOf(context)?.showSnackBar(SnackBar(content: Text(t.droneCheckFormat)));
      return;
    }
    final r = await act<Json>(context, () => _api.createPlan({
          'equipmentId': f['equipmentId'],
          'projectId': project,
          'siteName': f['siteName'],
          'facilityName': f['facilityName'],
          'purpose': f['purpose'],
          'plannedFrom': from,
          'plannedTo': to,
          'maxAltM': f['maxAltM'],
          'area': area,
          if ('${f['reservationId'] ?? ''}'.isNotEmpty) 'reservationId': f['reservationId'],
        }), ok: (_) => t.droneCreatePlan);
    if (r != null && mounted) context.go('/drone/plans/${r['id']}');
  }

  @override
  Widget build(BuildContext context) {
    final canWrite = context.hasRole(const ['PM', 'ENG', 'ADMIN']);
    final t = context.l10n;
    return PageScaffold(title: t.dronePlansTitle, children: [
      Banner2(t.droneFlowNote),
      Wrap(spacing: 12, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
        ProjectPicker(value: _project, onChanged: (v) => setState(() => _project = v)),
        if (canWrite && _project != null)
          FilledButton.icon(key: const ValueKey('drone-plan-new'), onPressed: _create, icon: const Icon(Icons.add, size: 18), label: Text(t.droneCreatePlan)),
      ]),
      const SizedBox(height: 12),
      if (_project != null)
        Loader<List<Json>>(
          deps: [_project, _v],
          load: () => _api.plans(_project),
          builder: (context, plans, reload) => Section(
            title: t.dronePlansCount('${plans.length}'),
            actions: [IconButton(tooltip: t.droneRefresh, onPressed: () => setState(() => _v++), icon: const Icon(Icons.refresh))],
            child: DataTableView<Json>(
              tableKey: const ValueKey('drone-plans'),
              rows: plans,
              empty: t.droneNoPlans,
              onTap: (p) => context.go('/drone/plans/${p['id']}'),
              columns: [
                jc(t.droneSite, 'siteName'),
                jc(t.droneFacility, 'facilityName'),
                Col(t.droneAircraft, (p) => p['equipmentCode'], text: (p) => '${p['equipmentCode'] ?? '—'} (${p['registrationNo'] ?? '—'})'),
                Col(t.droneColPlannedFrom, (p) => p['plannedFrom'], text: (p) => fmtKst(p['plannedFrom'])),
                jc(t.droneColAltM, 'maxAltM', numeric: true),
                jc(t.droneColAuthorityNo, 'authorityApprovalNo'),
                Col(t.droneColStatus, (p) => p['status'], cell: (p) => StatusBadge(flightPlanStatusLabel['${p['status']}'] ?? '${p['status']}', tone: planTone(p['status']))),
              ],
            ),
          ),
        ),
    ]);
  }
}

// ================================================================== 비행계획 상세(검사 · 승인 · 비행 기록 · 영상)

class DronePlanDetailPage extends StatefulWidget {
  const DronePlanDetailPage({super.key, required this.id, this.chooser = chooseFile});
  final String id;
  final FileChooser chooser;
  @override
  State<DronePlanDetailPage> createState() => _DronePlanDetailPageState();
}

class _DronePlanDetailPageState extends State<DronePlanDetailPage> {
  int _v = 0;
  DroneApi get _api => DroneApi(context.api.client);
  void _bump() => setState(() => _v++);

  Future<void> _authority(Json p) async {
    final t = context.l10n;
    final f = await formDialog(context, t.droneAuthorityTitle, [
      FSpec('authorityName', t.droneAuthorityName, initial: '지방항공청'), // 기본값은 서버에 저장되는 자료(기관 이름) — 번역하지 않는다
      FSpec('approvalNo', t.droneApprovalNo, required: true),
      FSpec('fromDate', t.droneApprovalFrom, kind: FKind.date, required: true, initial: fmtKst(p['plannedFrom']).split(' ').first),
      FSpec('toDate', t.droneApprovalTo, kind: FKind.date, required: true, initial: fmtKst(p['plannedTo']).split(' ').first),
      FSpec('photoPermitNo', t.dronePhotoPermitNo),
    ], submit: t.droneEnter, note: t.droneAuthorityNote);
    if (f == null || !mounted) return;
    final from = kstToUtcIso(f['fromDate'] as String?, '00:00');
    final to = kstToUtcIso(f['toDate'] as String?, '23:59');
    if (from == null || to == null) return;
    await act(context, () => _api.authority(widget.id, {
          'authorityName': f['authorityName'],
          'approvalNo': f['approvalNo'],
          'validFrom': from,
          'validTo': to,
          'photoPermitNo': f['photoPermitNo'],
        }), ok: (_) => t.droneAuthorityEntered, then: _bump);
  }

  Future<void> _reject() async {
    final t = context.l10n;
    final f = await formDialog(context, t.droneRejectTitle, [FSpec('reason', t.droneReason, kind: FKind.multiline, required: true)], submit: t.droneReject);
    if (f == null || !mounted) return;
    await act(context, () => _api.reject(widget.id, '${f['reason']}'), ok: (_) => t.droneReject, then: _bump);
  }

  Future<void> _cancel() async {
    final t = context.l10n;
    if (!await confirm(context, t.droneCancelConfirm, ok: t.droneCancelOk) || !mounted) return;
    await act(context, () => _api.cancel(widget.id, null), ok: (_) => t.droneStatusCancelled, then: _bump);
  }

  Future<void> _record(Json p) async {
    final t = context.l10n;
    final f = await formDialog(context, t.droneFlightRecord, [
      FSpec('date', t.droneFlightDate, kind: FKind.date, required: true, initial: fmtKst(p['plannedFrom']).split(' ').first),
      FSpec('from', t.droneTakeoffHhmm, required: true, initial: fmtKst(p['plannedFrom']).split(' ').last),
      FSpec('to', t.droneLandingHhmm, required: true, initial: fmtKst(p['plannedTo']).split(' ').last),
      FSpec('track', t.droneTrack, kind: FKind.multiline, required: true),
      FSpec('maxAltM', t.droneMaxAltOptional, kind: FKind.number),
      FSpec('withLog', t.droneAttachLog, kind: FKind.check, initial: true),
    ], submit: t.droneRecordSubmit, note: t.droneRecordNote);
    if (f == null || !mounted) return;
    final start = kstToUtcIso(f['date'] as String?, f['from'] as String?);
    final end = kstToUtcIso(f['date'] as String?, f['to'] as String?);
    final track = parsePoints(f['track'] as String?);
    if (start == null || end == null || track == null) {
      ScaffoldMessenger.maybeOf(context)?.showSnackBar(SnackBar(content: Text(t.droneCheckTrackFormat)));
      return;
    }
    final log = f['withLog'] == true ? await widget.chooser(video: false) : null;
    if (!mounted) return;
    await act<Json>(context, () async {
      final att = log == null ? null : await _api.uploadFlightLog(widget.id, log.$1, log.$2);
      return _api.record(widget.id, {
        'startedAt': start,
        'endedAt': end,
        'track': track,
        if (f['maxAltM'] != null) 'maxAltM': f['maxAltM'],
        'rawLogAttachmentId': ?att,
      });
    }, ok: (r) {
      final w = (r['warnings'] as List?) ?? const [];
      return w.isEmpty ? t.droneFlightRecord : t.droneRecordedWarn(w.join(', '));
    }, then: _bump);
  }

  Future<void> _uploadVideo(Json p) async {
    final file = await widget.chooser(video: true);
    if (file == null || !mounted) return;
    final t = context.l10n;
    final log = p['flightLog'] == null ? null : asJson(p['flightLog']);
    final v = await act<Json>(context, () async {
      final stored = await _api.uploadVideo(
        projectId: '${p['projectId']}',
        flightPlanId: widget.id,
        fileName: file.$1,
        bytes: file.$2,
        recordedAt: log?['startedAt'] as String?,
      );
      return _api.extract('${stored['id']}');
    }, ok: (v) => t.droneVideoStoredMsg('${v['fileName']}'), then: _bump);
    if (v != null && mounted) context.go('/drone/videos/${v['id']}');
  }

  @override
  Widget build(BuildContext context) => Loader<Json>(
        deps: [widget.id, _v],
        load: () => _api.plan(widget.id),
        builder: (context, p, _) {
          final status = '${p['status'] ?? ''}';
          final allowed = {for (final a in (p['allowedActions'] as List?) ?? const []) '$a'};
          final checks = asList(p['checks']);
          final blocking = blockingChecks(checks);
          final canWrite = context.hasRole(const ['PM', 'ENG', 'ADMIN']);
          final canApprove = context.hasRole(const ['PM', 'ADMIN']);
          final log = p['flightLog'] == null ? null : asJson(p['flightLog']);
          final t = context.l10n;
          return PageScaffold(title: t.dronePlanTitle('${p['siteName'] ?? ''}'), children: [
            Wrap(spacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
              StatusBadge(flightPlanStatusLabel[status] ?? status, tone: planTone(status)),
              Steps(flightPlanSteps, status),
            ]),
            const SizedBox(height: 8),
            KvList({
              t.droneSite: p['siteName'],
              t.droneFacility: p['facilityName'],
              t.dronePurpose: p['purpose'],
              t.dronePlanKst: '${fmtKst(p['plannedFrom'])} ~ ${fmtKst(p['plannedTo'])}',
              t.droneMaxAlt: '${p['maxAltM']} m',
              t.dronePilot: short(p['pilotId']),
              t.droneReservation: p['reservationId'] == null ? t.droneNotLinked : short(p['reservationId']),
              t.droneAuthority: p['authorityApprovalNo'] == null
                  ? t.droneNotEntered
                  : '${p['authorityName'] ?? ''} ${p['authorityApprovalNo']} (${fmtKst(p['authorityValidFrom'])} ~ ${fmtKst(p['authorityValidTo'])})',
              if (p['decisionReason'] != null) t.droneRejectReason: p['decisionReason'],
            }),
            const SizedBox(height: 12),
            Section(
              title: t.dronePreChecks,
              child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                if (blocking.isNotEmpty && (status == 'DRAFT' || status == 'REJECTED' || status == 'SUBMITTED'))
                  Banner2(t.droneBlockingItems(blocking.join(', ')), tone: Tone.danger),
                for (final c in checks)
                  ListTile(
                    key: ValueKey('check-${c['code']}'),
                    dense: true,
                    leading: Icon(c['ok'] == true ? Icons.check_circle : (c['level'] == 'BLOCK' ? Icons.block : Icons.info_outline),
                        color: toneColor(context, checkTone(c))),
                    title: Text(c['level'] == 'WARN' ? t.droneCheckWarnTitle('${flightCheckLabel[c['code']] ?? c['code']}') : '${flightCheckLabel[c['code']] ?? c['code']}'),
                    subtitle: Text('${c['detail'] ?? ''}'),
                  ),
              ]),
            ),
            Wrap(spacing: 8, runSpacing: 8, children: [
              if (canWrite && allowed.contains('ENTER_AUTHORITY'))
                OutlinedButton(key: const ValueKey('drone-authority'), onPressed: () => _authority(p), child: Text(t.droneAuthorityButton)),
              if (canWrite && allowed.contains('SUBMIT'))
                FilledButton(
                    key: const ValueKey('drone-submit'),
                    onPressed: () => act(context, () => _api.submit(widget.id), ok: (_) => t.droneSubmit, then: _bump),
                    child: Text(t.droneSubmit)),
              if (canApprove && allowed.contains('APPROVE'))
                FilledButton(
                    key: const ValueKey('drone-approve'),
                    onPressed: '${p['createdBy']}' == context.me || '${p['pilotId']}' == context.me
                        ? null
                        : () => act(context, () => _api.approve(widget.id), ok: (_) => t.droneApprove, then: _bump),
                    child: Text(t.droneApprove)),
              if (canApprove && allowed.contains('REJECT'))
                OutlinedButton(key: const ValueKey('drone-reject'), onPressed: _reject, child: Text(t.droneRejectButton)),
              if (canWrite && allowed.contains('RECORD_FLIGHT'))
                FilledButton.tonal(key: const ValueKey('drone-record'), onPressed: () => _record(p), child: Text(t.droneRecordButton)),
              if (canWrite && allowed.contains('CANCEL'))
                TextButton(key: const ValueKey('drone-cancel'), onPressed: _cancel, child: Text(t.droneCancelPlan)),
            ]),
            if (canApprove && allowed.contains('APPROVE') && ('${p['createdBy']}' == context.me || '${p['pilotId']}' == context.me))
              Text(t.droneFourEyes),
            const SizedBox(height: 12),
            if (log != null)
              Section(
                title: t.droneFlightRecord,
                child: KvList({
                  t.droneTakeoffLanding: '${fmtKst(log['startedAt'])} ~ ${fmtKst(log['endedAt'])}',
                  t.droneActualTime: t.droneMinutes('${log['actualMinutes']}'),
                  t.droneMaxAlt: '${log['maxAltM']} m',
                  t.droneOutOfArea: log['outOfArea'] == true ? t.droneExists : t.droneNone,
                  t.droneOutsidePeriod: log['outsideApprovalPeriod'] == true ? t.droneYes : t.droneNo,
                  t.droneLogFile: log['rawLogAttachmentId'] == null ? t.droneNone : short(log['rawLogAttachmentId']),
                }),
              ),
            if (status == 'COMPLETED' || status == 'APPROVED')
              Loader<List<Json>>(
                deps: [widget.id, _v],
                load: () => _api.videos(flightPlanId: widget.id),
                builder: (context, videos, _) => Section(
                  title: t.droneVideosCount('${videos.length}'),
                  actions: [
                    if (canWrite && status == 'COMPLETED')
                      FilledButton.icon(
                          key: const ValueKey('drone-video-upload'),
                          onPressed: () => _uploadVideo(p),
                          icon: const Icon(Icons.video_file, size: 18),
                          label: Text(t.droneUploadVideo)),
                  ],
                  child: DataTableView<Json>(
                    rows: videos,
                    searchable: false,
                    empty: status == 'COMPLETED' ? t.droneNoVideos : t.droneVideosAfterRecord,
                    onTap: (v) => context.go('/drone/videos/${v['id']}'),
                    columns: [
                      jc(t.droneColFile, 'fileName'),
                      Col(t.droneColStatus, (v) => v['status'], text: (v) => videoStatusLabel['${v['status']}'] ?? '${v['status']}'),
                      jc(t.droneColSizeB, 'sizeBytes', numeric: true),
                      jc(t.droneColExtract, 'extractStatus'),
                      jc(t.droneFrame, 'frameCount', numeric: true),
                      jc('sha256', 'sha256', fmt: short),
                    ],
                  ),
                ),
              ),
            Section(
              title: t.droneHistory,
              child: DataTableView<Json>(rows: asList(p['events']), searchable: false, columns: [
                Col(t.droneColTimeKst, (e) => e['at'], text: (e) => fmtKst(e['at'])),
                jc(t.droneColAction, 'action'),
                Col(t.droneColStatus, (e) => e['toStatus'], text: (e) => '${e['fromStatus'] ?? '—'} → ${e['toStatus']}'),
                jc(t.droneColActor, 'actorId', fmt: short),
              ]),
            ),
          ]);
        },
      );
}

// ================================================================== 영상 · 프레임 갤러리

class DroneVideoPage extends StatefulWidget {
  const DroneVideoPage({super.key, required this.id});
  final String id;
  @override
  State<DroneVideoPage> createState() => _DroneVideoPageState();
}

class _DroneVideoPageState extends State<DroneVideoPage> {
  int _v = 0;
  DroneApi get _api => DroneApi(context.api.client);

  @override
  Widget build(BuildContext context) => Loader<Json>(
        deps: [widget.id, _v],
        load: () => _api.video(widget.id),
        builder: (context, v, _) {
          final job = '${v['extractStatus'] ?? ''}';
          final canWrite = context.hasRole(const ['PM', 'ENG', 'ADMIN']);
          final flight = v['flight'] == null ? null : asJson(v['flight']);
          final t = context.l10n;
          return PageScaffold(title: t.droneVideoTitle('${v['fileName'] ?? ''}'), children: [
            KvList({
              t.droneColStatus: videoStatusLabel['${v['status']}'] ?? v['status'],
              t.droneSize: '${v['sizeBytes'] ?? v['declaredSize']} B',
              'sha256': v['sha256'],
              t.droneRecordedAt: fmtKst(v['recordedAt']),
              t.droneFlight: flight == null ? t.droneNoFlightLink : '${flight['siteName'] ?? ''} · ${fmtKst(flight['startedAt'])} ~ ${fmtKst(flight['endedAt'])}',
              t.droneExtract: job.isEmpty ? t.droneNotRequested : t.droneExtractInfo(job, '${v['frameEveryMs']}', '${v['maxFrames']}'),
              if (v['rejectReason'] != null) t.droneRejectedReason: v['rejectReason'],
            }),
            const SizedBox(height: 8),
            Wrap(spacing: 8, children: [
              if (canWrite && v['status'] == 'STORED' && (job.isEmpty || job == 'DEAD' || job == 'CANCELLED'))
                FilledButton(
                    key: const ValueKey('drone-extract'),
                    onPressed: () => act(context, () => _api.extract(widget.id), ok: (_) => t.droneExtractRequested, then: () => setState(() => _v++)),
                    child: Text(t.droneExtract)),
              TextButton.icon(key: const ValueKey('drone-video-refresh'), onPressed: () => setState(() => _v++), icon: const Icon(Icons.refresh, size: 18), label: Text(t.droneRefresh)),
            ]),
            if (job == 'QUEUED' || job == 'RUNNING' || job == 'FAILED')
              Banner2(t.droneExtracting),
            const SizedBox(height: 8),
            Loader<List<Json>>(
              deps: [widget.id, _v],
              load: () => _api.frames(widget.id),
              builder: (context, frames, _) => Section(
                title: t.droneFramesCount('${frames.length}'),
                child: frames.isEmpty
                    ? Text(t.droneNoFrames)
                    : Wrap(spacing: 12, runSpacing: 12, children: [
                        for (final f in frames)
                          FrameCard(
                            key: ValueKey('frame-${f['frameIndex']}'),
                            frame: f,
                            image: _api.frameImage('${f['attachmentId']}').catchError((_) => Uint8List(0)),
                            onReview: () => context.go('/drone/frames/${f['attachmentId']}/review?project=${v['projectId']}'),
                          ),
                      ]),
              ),
            ),
          ]);
        },
      );
}

/// 프레임 1장 카드: 썸네일 · 영상 시각 · 위치 · 균열 Job/제안 · AI 검토 이동
class FrameCard extends StatelessWidget {
  const FrameCard({super.key, required this.frame, required this.image, required this.onReview});
  final Json frame;
  final Future<Uint8List> image;
  final VoidCallback onReview;

  @override
  Widget build(BuildContext context) => SizedBox(
        width: 260,
        child: Card(
          child: Padding(
            padding: const EdgeInsets.all(8),
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              AspectRatio(
                aspectRatio: 5 / 3,
                child: FutureBuilder<Uint8List>(
                  future: image,
                  builder: (context, s) => s.data == null || s.data!.isEmpty
                      ? Container(color: Theme.of(context).colorScheme.surfaceContainerHighest, alignment: Alignment.center, child: Text(context.l10n.droneFrame))
                      : Image.memory(s.data!, fit: BoxFit.cover, gaplessPlayback: true),
                ),
              ),
              const SizedBox(height: 4),
              Text('#${frame['frameIndex']} · ${frame['clock']}', style: Theme.of(context).textTheme.titleSmall),
              Text(geoText(frame), style: Theme.of(context).textTheme.bodySmall),
              Text(crackText(frame), style: Theme.of(context).textTheme.bodySmall),
              Align(
                alignment: Alignment.centerRight,
                child: TextButton(key: ValueKey('frame-review-${frame['frameIndex']}'), onPressed: onReview, child: Text(context.l10n.droneAiReview)),
              ),
            ]),
          ),
        ),
      );
}

// ================================================================== 프레임 AI 균열 검토(기존 화면 부품 재사용)

class DroneFrameReviewPage extends StatefulWidget {
  const DroneFrameReviewPage({super.key, required this.attachmentId, this.initialProject});
  final String attachmentId;
  final String? initialProject;
  @override
  State<DroneFrameReviewPage> createState() => _DroneFrameReviewPageState();
}

class _DroneFrameReviewPageState extends State<DroneFrameReviewPage> {
  String? _round;
  DroneApi get _api => DroneApi(context.api.client);

  Future<(Json, String)> _load() async {
    final f = await _api.frame(widget.attachmentId);
    final project = widget.initialProject ?? '${(await _api.video('${f['videoId']}'))['projectId']}';
    return (f, project);
  }

  @override
  Widget build(BuildContext context) => Loader<(Json, String)>(
        deps: [widget.attachmentId],
        load: _load,
        builder: (context, d, _) {
          final (f, project) = d;
          final t = context.l10n;
          return PageScaffold(title: t.droneFrameReviewTitle('${f['frameIndex'] ?? ''}'), children: [
            Banner2(t.droneMemoBanner('${f['memo'] ?? ''}')),
            Loader<List<Json>>(
              deps: [project],
              load: () => _api.rounds(project),
              builder: (context, rounds, _) => rounds.isEmpty
                  ? Text(t.droneNoRounds)
                  : JsonDropdown(
                      key: const ValueKey('drone-round'),
                      items: rounds,
                      value: _round,
                      label: t.droneRoundLabel,
                      width: 360,
                      text: (r) => t.droneRoundText('${r['roundNo']}', '${r['surveyType']}', '${r['status']}'),
                      onChanged: (v) => setState(() => _round = v),
                    ),
            ),
            const SizedBox(height: 12),
            if (_round != null)
              PhotoCrackReview(
                key: ValueKey('drone-review-${widget.attachmentId}-$_round'),
                api: CrackReviewApi(context.api.client),
                projectId: project,
                roundId: _round!,
                photo: {'attachmentId': widget.attachmentId, 'serverSha256': f['sha256'], 'photoId': f['id']},
                draftMemo: f['memo'] as String?,
              ),
          ]);
        },
      );
}
