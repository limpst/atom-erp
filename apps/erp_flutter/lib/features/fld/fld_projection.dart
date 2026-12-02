import '../../api/http_client.dart';

/// 서버가 받아들인 결함 이벤트(pull 로 받은 다른 기기 것 + 내 기기에서 ACCEPTED 된 것)로 만든 기기 쪽 결함 상태.
/// 규칙은 서버 DefectState 와 같다 — 같은 필드는 HLC 가 큰 값이 이긴다(LWW, 문자열 비교 = 시간순), 삭제는 이긴다(REMOVE_WINS),
/// 생성 정보(zoneId · code)는 처음 한 번. 충돌 판정(CONFLICT)은 서버가 push 때 하므로 여기 들어오는 것은 이미 받아들여진 이벤트뿐이다.
/// 그래서 이벤트가 도착한 순서와 상관없이 서버 정본과 같은 값이 된다.
class RemoteDefect {
  RemoteDefect(this.defectId);
  final String defectId;
  String? zoneId, code, typeCode, subtypeCode, deviceId;
  List<double>? coords;
  String? geomType;
  bool removed = false;
  bool mine = false;
  int lastSeq = 0;
  final Map<String, Object?> attrs = {};
  final Set<String> photos = {};
  final Map<String, String> fieldHlc = {};

  /// 핀 위치(Point 는 그 점, LineString · Polygon 은 첫 점)
  (double, double)? get uv => coords == null || coords!.length < 2 ? null : (coords![0], coords![1]);

  bool _lww(String field, String? hlc, void Function() change) {
    final cur = fieldHlc[field];
    if (cur != null && (hlc == null || cur.compareTo(hlc) >= 0)) return false;
    change();
    if (hlc != null) fieldHlc[field] = hlc;
    return true;
  }

  void apply(Json e, {bool mine = false}) {
    final p = asJson(e['payload']);
    final hlc = e['hlc'] as String?;
    final seq = (e['seq'] as num?)?.toInt() ?? 0;
    switch (e['eventType']) {
      case 'DefectCreated':
        zoneId ??= p['zoneId'] as String?;
        deviceId ??= e['deviceId'] as String?;
        code ??= asJson(p['_server'])['code'] as String?;
        this.mine = this.mine || mine;
        _lww('type', hlc, () {
          typeCode = p['typeCode'] as String?;
          subtypeCode = p['subtypeCode'] as String?;
        });
        _lww('geom', hlc, () => _geom(p['geomNorm']));
      case 'DefectGeometryChanged':
        _lww('geom', hlc, () => _geom(p['geomNorm']));
      case 'DefectClassified':
        _lww('type', hlc, () {
          typeCode = p['typeCode'] as String?;
          subtypeCode = p['subtypeCode'] as String?;
        });
      case 'DefectMeasured':
        if (asJson(p['_server'])['provisional'] != true) {
          final item = '${p['item']}';
          _lww('attrs.$item', hlc, () => attrs[item] = p['value']);
        }
      case 'DefectAttributesSet':
        asJson(p['fields']).forEach((k, v) => _lww('attrs.$k', hlc, () => attrs[k] = v));
      case 'PhotoAttached':
        final id = '${p['photoId']}';
        _lww('photo:$id', hlc, () => photos.add(id));
      case 'PhotoDetached':
        final id = '${p['photoId']}';
        _lww('photo:$id', hlc, () => photos.remove(id));
      case 'DefectRemoved':
        removed = true;
        _lww('removed', hlc, () {});
    }
    if (seq > lastSeq) lastSeq = seq;
  }

  void _geom(Object? g) {
    final j = asJson(g);
    geomType = j['type'] as String?;
    final c = j['coords'];
    List<double>? first;
    if (c is List && c.isNotEmpty) {
      if (c.first is num) {
        first = c.map((x) => (x as num).toDouble()).toList();
      } else if (c.first is List) {
        final f = c.first as List;
        // LineString [[u,v],…] 또는 Polygon [[[u,v],…]]
        final pt = f.isNotEmpty && f.first is List ? f.first as List : f;
        first = pt.whereType<num>().map((x) => x.toDouble()).toList();
      }
    }
    coords = first;
  }

  Json toJson() => {
        'defectId': defectId,
        'zoneId': zoneId,
        'code': code,
        'typeCode': typeCode,
        'subtypeCode': subtypeCode,
        'deviceId': deviceId,
        'coords': coords,
        'geomType': geomType,
        'removed': removed,
        'mine': mine,
        'lastSeq': lastSeq,
        'attrs': attrs,
        'photos': photos.toList(),
        'fieldHlc': fieldHlc,
      };

  factory RemoteDefect.fromJson(Json j) {
    final d = RemoteDefect('${j['defectId']}')
      ..zoneId = j['zoneId'] as String?
      ..code = j['code'] as String?
      ..typeCode = j['typeCode'] as String?
      ..subtypeCode = j['subtypeCode'] as String?
      ..deviceId = j['deviceId'] as String?
      ..coords = (j['coords'] as List?)?.map((x) => (x as num).toDouble()).toList()
      ..geomType = j['geomType'] as String?
      ..removed = j['removed'] == true
      ..mine = j['mine'] == true
      ..lastSeq = (j['lastSeq'] as num?)?.toInt() ?? 0;
    d.attrs.addAll(asJson(j['attrs']));
    d.photos.addAll((j['photos'] as List? ?? const []).map((x) => '$x'));
    asJson(j['fieldHlc']).forEach((k, v) => d.fieldHlc[k] = '$v');
    return d;
  }
}

/// 회차 1개의 pull 상태 — 커서(changeToken · lastSeq) + 결함 상태 + 마지막 응답 요약
class RoundPullState {
  RoundPullState(this.roundId);
  final String roundId;
  String? changeToken;
  int lastSeq = 0;
  DateTime? pulledAt;
  bool pendingVisibility = false;
  int openConflicts = 0;
  final Map<String, RemoteDefect> defects = {};

  RemoteDefect defect(String id) => defects.putIfAbsent(id, () => RemoteDefect(id));

  /// 이벤트 1개 반영(pull 의 events[] 원소 또는 내 ACCEPTED op)
  void apply(Json e, {bool mine = false}) {
    final id = e['defectId'] as String?;
    if (id == null) return;
    defect(id).apply(e, mine: mine);
  }

  Iterable<RemoteDefect> visible(String? zoneId) =>
      defects.values.where((d) => !d.removed && d.uv != null && (zoneId == null || d.zoneId == zoneId));

  Json toJson() => {
        'roundId': roundId,
        'changeToken': changeToken,
        'lastSeq': lastSeq,
        'pulledAt': pulledAt?.toIso8601String(),
        'pendingVisibility': pendingVisibility,
        'openConflicts': openConflicts,
        'defects': [for (final d in defects.values) d.toJson()],
      };

  factory RoundPullState.fromJson(Json j) {
    final s = RoundPullState('${j['roundId']}')
      ..changeToken = j['changeToken'] as String?
      ..lastSeq = (j['lastSeq'] as num?)?.toInt() ?? 0
      ..pulledAt = DateTime.tryParse('${j['pulledAt']}')
      ..pendingVisibility = j['pendingVisibility'] == true
      ..openConflicts = (j['openConflicts'] as num?)?.toInt() ?? 0;
    for (final d in asList(j['defects'])) {
      final r = RemoteDefect.fromJson(d);
      s.defects[r.defectId] = r;
    }
    return s;
  }
}
