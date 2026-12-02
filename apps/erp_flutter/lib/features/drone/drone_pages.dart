import 'dart:typed_data';

import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:image_picker/image_picker.dart';
import 'package:material_ui/material_ui.dart';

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
  final f = await pickFile(accept: video ? 'video/mp4,video/quicktime,.mp4,.mov' : 'application/pdf,image/png,image/jpeg');
  if (f != null || kIsWeb) return f;
  final x = video ? await ImagePicker().pickVideo(source: ImageSource.gallery) : await ImagePicker().pickImage(source: ImageSource.gallery);
  return x == null ? null : (x.name, await x.readAsBytes());
}

const _flowNote = '비행계획 → 관할 기관 비행승인 입력(승인번호 · 기간, 외부 기관 API 는 부르지 않음) → 사전 검사(조종자 자격 · 보험 · 검교정 · 예약) → '
    '제출 → 승인(작성자 · 조종자가 아닌 PM) → 비행 기록(실제 시간 · 경로 · 로그 파일) → 영상 업로드 → 프레임 추출 → AI 균열 검토 → 결함 초안. '
    '3D 재구성은 다음 단계입니다.';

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
    if (drones.isEmpty) {
      ScaffoldMessenger.maybeOf(context)?.showSnackBar(const SnackBar(content: Text('드론(UAV) 장비가 없습니다 — 장비 · 교정 화면에서 등록하세요')));
      return;
    }
    final droneIds = {for (final d in drones) '${d['id']}'};
    final f = await formDialog(context, '비행계획 등록', [
      FSpec('equipmentId', '기체', kind: FKind.select, options: {for (final d in drones) '${d['id']}': '${d['code']} · ${d['model'] ?? ''}'}),
      const FSpec('siteName', '현장', required: true),
      const FSpec('facilityName', '시설물'),
      const FSpec('purpose', '목적'),
      FSpec('date', '비행일(KST)', kind: FKind.date, required: true, initial: todayIso()),
      const FSpec('from', '시작 (HH:mm)', required: true, initial: '10:00'),
      const FSpec('to', '종료 (HH:mm)', required: true, initial: '10:40'),
      const FSpec('maxAltM', '최대 고도(m)', kind: FKind.number, required: true, initial: 60),
      const FSpec('area', '비행 구역 (경도,위도; … 3점 이상)', kind: FKind.multiline, required: true,
          initial: '127.000,37.500; 127.010,37.500; 127.010,37.510; 127.000,37.510'),
      FSpec('reservationId', '장비 예약 연결', kind: FKind.select, initial: '', options: {
        '': '연결 안 함',
        for (final r in res.where((r) => droneIds.contains('${r['equipment_id']}')))
          '${r['id']}': '${r['from_date']} ~ ${r['to_date']} · ${r['status']}',
      }),
    ], submit: '등록', note: '조종자는 등록하는 사람(본인)입니다. 검사 결과는 등록 뒤 상세 화면에서 봅니다.');
    if (f == null || !mounted) return;
    final from = kstToUtcIso(f['date'] as String?, f['from'] as String?);
    final to = kstToUtcIso(f['date'] as String?, f['to'] as String?);
    final area = parsePoints(f['area'] as String?, min: 3);
    if (from == null || to == null || area == null) {
      ScaffoldMessenger.maybeOf(context)?.showSnackBar(const SnackBar(content: Text('날짜 · 시각 · 구역 형식을 확인하세요')));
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
        }), ok: (_) => '비행계획 등록');
    if (r != null && mounted) context.go('/drone/plans/${r['id']}');
  }

  @override
  Widget build(BuildContext context) {
    final canWrite = context.hasRole(const ['PM', 'ENG', 'ADMIN']);
    return PageScaffold(title: '드론 점검 · 비행계획', children: [
      const Banner2(_flowNote),
      Wrap(spacing: 12, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
        ProjectPicker(value: _project, onChanged: (v) => setState(() => _project = v)),
        if (canWrite && _project != null)
          FilledButton.icon(key: const ValueKey('drone-plan-new'), onPressed: _create, icon: const Icon(Icons.add, size: 18), label: const Text('비행계획 등록')),
      ]),
      const SizedBox(height: 12),
      if (_project != null)
        Loader<List<Json>>(
          deps: [_project, _v],
          load: () => _api.plans(_project),
          builder: (context, plans, reload) => Section(
            title: '비행계획 (${plans.length})',
            actions: [IconButton(tooltip: '새로고침', onPressed: () => setState(() => _v++), icon: const Icon(Icons.refresh))],
            child: DataTableView<Json>(
              tableKey: const ValueKey('drone-plans'),
              rows: plans,
              empty: '비행계획이 없습니다',
              onTap: (p) => context.go('/drone/plans/${p['id']}'),
              columns: [
                jc('현장', 'siteName'),
                jc('시설물', 'facilityName'),
                Col('기체', (p) => p['equipmentCode'], text: (p) => '${p['equipmentCode'] ?? '—'} (${p['registrationNo'] ?? '—'})'),
                Col('계획 시작(KST)', (p) => p['plannedFrom'], text: (p) => fmtKst(p['plannedFrom'])),
                jc('고도(m)', 'maxAltM', numeric: true),
                jc('관할 승인번호', 'authorityApprovalNo'),
                Col('상태', (p) => p['status'], cell: (p) => StatusBadge(flightPlanStatusLabel['${p['status']}'] ?? '${p['status']}', tone: planTone(p['status']))),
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
    final f = await formDialog(context, '관할 기관 비행승인 입력', [
      const FSpec('authorityName', '관할 기관', initial: '지방항공청'),
      const FSpec('approvalNo', '승인번호', required: true),
      FSpec('fromDate', '승인 시작일(KST)', kind: FKind.date, required: true, initial: fmtKst(p['plannedFrom']).split(' ').first),
      FSpec('toDate', '승인 종료일(KST, 그날 끝까지)', kind: FKind.date, required: true, initial: fmtKst(p['plannedTo']).split(' ').first),
      const FSpec('photoPermitNo', '항공촬영 허가번호'),
    ], submit: '입력', note: '외부 기관 시스템은 부르지 않습니다. 받은 승인서의 번호 · 기간을 그대로 적습니다.');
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
        }), ok: (_) => '관할 기관 승인 입력', then: _bump);
  }

  Future<void> _reject() async {
    final f = await formDialog(context, '비행계획 반려', [const FSpec('reason', '사유', kind: FKind.multiline, required: true)], submit: '반려');
    if (f == null || !mounted) return;
    await act(context, () => _api.reject(widget.id, '${f['reason']}'), ok: (_) => '반려', then: _bump);
  }

  Future<void> _cancel() async {
    if (!await confirm(context, '이 비행계획을 취소할까요?', ok: '취소하기') || !mounted) return;
    await act(context, () => _api.cancel(widget.id, null), ok: (_) => '취소', then: _bump);
  }

  Future<void> _record(Json p) async {
    final f = await formDialog(context, '비행 기록', [
      FSpec('date', '비행일(KST)', kind: FKind.date, required: true, initial: fmtKst(p['plannedFrom']).split(' ').first),
      FSpec('from', '이륙 (HH:mm)', required: true, initial: fmtKst(p['plannedFrom']).split(' ').last),
      FSpec('to', '착륙 (HH:mm)', required: true, initial: fmtKst(p['plannedTo']).split(' ').last),
      const FSpec('track', '비행 경로 (경도,위도,고도; …)', kind: FKind.multiline, required: true),
      const FSpec('maxAltM', '최대 고도(m, 비우면 경로 최댓값)', kind: FKind.number),
      const FSpec('withLog', '로그 파일(PDF · 이미지) 첨부', kind: FKind.check, initial: true),
    ], submit: '기록', note: '조종자 본인만 기록할 수 있습니다. 구역 밖 · 승인 기간 밖 비행은 경고로 남습니다.');
    if (f == null || !mounted) return;
    final start = kstToUtcIso(f['date'] as String?, f['from'] as String?);
    final end = kstToUtcIso(f['date'] as String?, f['to'] as String?);
    final track = parsePoints(f['track'] as String?);
    if (start == null || end == null || track == null) {
      ScaffoldMessenger.maybeOf(context)?.showSnackBar(const SnackBar(content: Text('시각 · 경로 형식을 확인하세요')));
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
      return w.isEmpty ? '비행 기록' : '비행 기록 (경고: ${w.join(', ')})';
    }, then: _bump);
  }

  Future<void> _uploadVideo(Json p) async {
    final file = await widget.chooser(video: true);
    if (file == null || !mounted) return;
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
    }, ok: (v) => '영상 보관 · 프레임 추출 요청 — ${v['fileName']}', then: _bump);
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
          return PageScaffold(title: '비행계획 — ${p['siteName'] ?? ''}', children: [
            Wrap(spacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
              StatusBadge(flightPlanStatusLabel[status] ?? status, tone: planTone(status)),
              Steps(flightPlanSteps, status),
            ]),
            const SizedBox(height: 8),
            KvList({
              '현장': p['siteName'],
              '시설물': p['facilityName'],
              '목적': p['purpose'],
              '계획(KST)': '${fmtKst(p['plannedFrom'])} ~ ${fmtKst(p['plannedTo'])}',
              '최대 고도': '${p['maxAltM']} m',
              '조종자': short(p['pilotId']),
              '예약': p['reservationId'] == null ? '연결 안 함' : short(p['reservationId']),
              '관할 승인': p['authorityApprovalNo'] == null
                  ? '미입력'
                  : '${p['authorityName'] ?? ''} ${p['authorityApprovalNo']} (${fmtKst(p['authorityValidFrom'])} ~ ${fmtKst(p['authorityValidTo'])})',
              if (p['decisionReason'] != null) '반려 사유': p['decisionReason'],
            }),
            const SizedBox(height: 12),
            Section(
              title: '사전 검사',
              child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                if (blocking.isNotEmpty && (status == 'DRAFT' || status == 'REJECTED' || status == 'SUBMITTED'))
                  Banner2('제출 · 승인을 막는 항목: ${blocking.join(', ')}', tone: Tone.danger),
                for (final c in checks)
                  ListTile(
                    key: ValueKey('check-${c['code']}'),
                    dense: true,
                    leading: Icon(c['ok'] == true ? Icons.check_circle : (c['level'] == 'BLOCK' ? Icons.block : Icons.info_outline),
                        color: toneColor(context, checkTone(c))),
                    title: Text('${flightCheckLabel[c['code']] ?? c['code']}${c['level'] == 'WARN' ? ' (참고)' : ''}'),
                    subtitle: Text('${c['detail'] ?? ''}'),
                  ),
              ]),
            ),
            Wrap(spacing: 8, runSpacing: 8, children: [
              if (canWrite && allowed.contains('ENTER_AUTHORITY'))
                OutlinedButton(key: const ValueKey('drone-authority'), onPressed: () => _authority(p), child: const Text('관할 기관 승인 입력…')),
              if (canWrite && allowed.contains('SUBMIT'))
                FilledButton(
                    key: const ValueKey('drone-submit'),
                    onPressed: () => act(context, () => _api.submit(widget.id), ok: (_) => '제출', then: _bump),
                    child: const Text('제출')),
              if (canApprove && allowed.contains('APPROVE'))
                FilledButton(
                    key: const ValueKey('drone-approve'),
                    onPressed: '${p['createdBy']}' == context.me || '${p['pilotId']}' == context.me
                        ? null
                        : () => act(context, () => _api.approve(widget.id), ok: (_) => '승인', then: _bump),
                    child: const Text('승인')),
              if (canApprove && allowed.contains('REJECT'))
                OutlinedButton(key: const ValueKey('drone-reject'), onPressed: _reject, child: const Text('반려…')),
              if (canWrite && allowed.contains('RECORD_FLIGHT'))
                FilledButton.tonal(key: const ValueKey('drone-record'), onPressed: () => _record(p), child: const Text('비행 기록…')),
              if (canWrite && allowed.contains('CANCEL'))
                TextButton(key: const ValueKey('drone-cancel'), onPressed: _cancel, child: const Text('계획 취소')),
            ]),
            if (canApprove && allowed.contains('APPROVE') && ('${p['createdBy']}' == context.me || '${p['pilotId']}' == context.me))
              const Text('작성자 · 조종자는 승인할 수 없습니다(4-eyes) — 다른 PM 이 승인합니다.'),
            const SizedBox(height: 12),
            if (log != null)
              Section(
                title: '비행 기록',
                child: KvList({
                  '이륙 ~ 착륙(KST)': '${fmtKst(log['startedAt'])} ~ ${fmtKst(log['endedAt'])}',
                  '실제 비행 시간': '${log['actualMinutes']} 분',
                  '최대 고도': '${log['maxAltM']} m',
                  '구역 이탈': log['outOfArea'] == true ? '있음' : '없음',
                  '승인 기간 밖': log['outsideApprovalPeriod'] == true ? '예' : '아니오',
                  '로그 파일': log['rawLogAttachmentId'] == null ? '없음' : short(log['rawLogAttachmentId']),
                }),
              ),
            if (status == 'COMPLETED' || status == 'APPROVED')
              Loader<List<Json>>(
                deps: [widget.id, _v],
                load: () => _api.videos(flightPlanId: widget.id),
                builder: (context, videos, _) => Section(
                  title: '드론 영상 (${videos.length})',
                  actions: [
                    if (canWrite && status == 'COMPLETED')
                      FilledButton.icon(
                          key: const ValueKey('drone-video-upload'),
                          onPressed: () => _uploadVideo(p),
                          icon: const Icon(Icons.video_file, size: 18),
                          label: const Text('영상 업로드 · 프레임 추출')),
                  ],
                  child: DataTableView<Json>(
                    rows: videos,
                    searchable: false,
                    empty: status == 'COMPLETED' ? '올린 영상이 없습니다' : '비행 기록을 남긴 뒤 영상을 올립니다',
                    onTap: (v) => context.go('/drone/videos/${v['id']}'),
                    columns: [
                      jc('파일', 'fileName'),
                      Col('상태', (v) => v['status'], text: (v) => videoStatusLabel['${v['status']}'] ?? '${v['status']}'),
                      jc('크기(B)', 'sizeBytes', numeric: true),
                      jc('추출', 'extractStatus'),
                      jc('프레임', 'frameCount', numeric: true),
                      jc('sha256', 'sha256', fmt: short),
                    ],
                  ),
                ),
              ),
            Section(
              title: '이력',
              child: DataTableView<Json>(rows: asList(p['events']), searchable: false, columns: [
                Col('시각(KST)', (e) => e['at'], text: (e) => fmtKst(e['at'])),
                jc('동작', 'action'),
                Col('상태', (e) => e['toStatus'], text: (e) => '${e['fromStatus'] ?? '—'} → ${e['toStatus']}'),
                jc('처리자', 'actorId', fmt: short),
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
          return PageScaffold(title: '드론 영상 — ${v['fileName'] ?? ''}', children: [
            KvList({
              '상태': videoStatusLabel['${v['status']}'] ?? v['status'],
              '크기': '${v['sizeBytes'] ?? v['declaredSize']} B',
              'sha256': v['sha256'],
              '촬영 시작(KST)': fmtKst(v['recordedAt']),
              '비행': flight == null ? '비행 기록 연결 없음(위치 = 텔레메트리만)' : '${flight['siteName'] ?? ''} · ${fmtKst(flight['startedAt'])} ~ ${fmtKst(flight['endedAt'])}',
              '프레임 추출': job.isEmpty ? '요청 전' : '$job (간격 ${v['frameEveryMs']} ms · 최대 ${v['maxFrames']}장)',
              if (v['rejectReason'] != null) '거부 사유': v['rejectReason'],
            }),
            const SizedBox(height: 8),
            Wrap(spacing: 8, children: [
              if (canWrite && v['status'] == 'STORED' && (job.isEmpty || job == 'DEAD' || job == 'CANCELLED'))
                FilledButton(
                    key: const ValueKey('drone-extract'),
                    onPressed: () => act(context, () => _api.extract(widget.id), ok: (_) => '프레임 추출 요청', then: () => setState(() => _v++)),
                    child: const Text('프레임 추출')),
              TextButton.icon(key: const ValueKey('drone-video-refresh'), onPressed: () => setState(() => _v++), icon: const Icon(Icons.refresh, size: 18), label: const Text('새로고침')),
            ]),
            if (job == 'QUEUED' || job == 'RUNNING' || job == 'FAILED')
              const Banner2('프레임 추출 중 — 워커(ffmpeg)가 꺼져 있으면 "대기" 로 남습니다. 새로고침으로 확인하세요.'),
            const SizedBox(height: 8),
            Loader<List<Json>>(
              deps: [widget.id, _v],
              load: () => _api.frames(widget.id),
              builder: (context, frames, _) => Section(
                title: '프레임 (${frames.length})',
                child: frames.isEmpty
                    ? const Text('추출된 프레임이 없습니다')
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
                      ? Container(color: Theme.of(context).colorScheme.surfaceContainerHighest, alignment: Alignment.center, child: const Text('프레임'))
                      : Image.memory(s.data!, fit: BoxFit.cover, gaplessPlayback: true),
                ),
              ),
              const SizedBox(height: 4),
              Text('#${frame['frameIndex']} · ${frame['clock']}', style: Theme.of(context).textTheme.titleSmall),
              Text(geoText(frame), style: Theme.of(context).textTheme.bodySmall),
              Text(crackText(frame), style: Theme.of(context).textTheme.bodySmall),
              Align(
                alignment: Alignment.centerRight,
                child: TextButton(key: ValueKey('frame-review-${frame['frameIndex']}'), onPressed: onReview, child: const Text('AI 검토 →')),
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
          return PageScaffold(title: '드론 프레임 AI 검토 — #${f['frameIndex'] ?? ''}', children: [
            Banner2('결함 초안 메모에 남길 위치: ${f['memo'] ?? ''}'),
            Loader<List<Json>>(
              deps: [project],
              load: () => _api.rounds(project),
              builder: (context, rounds, _) => rounds.isEmpty
                  ? const Text('이 프로젝트에 현장조사 회차가 없습니다 — 결함 초안을 넣을 회차를 먼저 만드세요(조사 회차 · 구역 설정)')
                  : JsonDropdown(
                      key: const ValueKey('drone-round'),
                      items: rounds,
                      value: _round,
                      label: '결함 초안을 넣을 조사 회차',
                      width: 360,
                      text: (r) => '${r['roundNo']}회차 · ${r['surveyType']} · ${r['status']}',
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
