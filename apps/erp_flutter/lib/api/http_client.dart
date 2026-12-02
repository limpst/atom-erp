import 'dart:convert';
import 'dart:typed_data';

import 'package:http/http.dart' as http;
import 'package:uuid/uuid.dart';

typedef Json = Map<String, dynamic>;

/// 공통 HTTP 클라이언트 — erp-web src/api/http.ts 와 같은 규약(설계 00 §9.1 · §9.2).
/// - POST: Idempotency-Key 자동 부여(호출자가 키를 넘기면 그 키 — 재시도 때 같은 응답 재생)
/// - PUT/PATCH: 마지막으로 받은 ETag 를 If-Match 로 자동 부여
/// - 오류: application/problem+json → [ProblemError] (code = CORE-xxx-nnn)

class ProblemError implements Exception {
  ProblemError(this.problem);
  final Json problem;
  int get status => (problem['status'] as num?)?.toInt() ?? 0;
  String? get code => problem['code'] as String?;
  String get title => (problem['title'] as String?) ?? 'HTTP $status';
  String get detail => (problem['detail'] as String?) ?? title;
  List<dynamic> get errors => (problem['errors'] as List?) ?? const [];
  @override
  String toString() => code == null ? detail : '[$code] $detail';
}

/// 경로별 최신 ETag(쿼리 · 끝 슬래시 제거한 경로 → "v3")
class EtagStore {
  final _m = <String, String>{};
  static String normalize(String path) => path.split('?').first.replaceAll(RegExp(r'/+$'), '');
  String? get(String path) => _m[normalize(path)];
  void set(String path, String etag) => _m[normalize(path)] = etag;
  void clear() => _m.clear();
}

class ApiResponse {
  ApiResponse({required this.data, required this.status, this.etag, this.replayed = false, this.headers = const {}, this.bytes});
  final dynamic data;
  final int status;
  final String? etag;
  final bool replayed;
  final Map<String, String> headers;
  final Uint8List? bytes;
}

typedef HeaderProvider = Map<String, String> Function();

const String apiPrefix = '/api/v1';
final _uuid = const Uuid();
String newIdempotencyKey() => _uuid.v4();

class ApiClient {
  ApiClient({required this.baseUrl, http.Client? httpClient, HeaderProvider? headers, String Function()? keyGen})
      : _http = httpClient ?? http.Client(),
        _headers = headers ?? (() => const {}),
        _keyGen = keyGen ?? newIdempotencyKey;

  /// 예: "" (같은 origin) · "http://10.0.2.2:8081"
  final String baseUrl;
  final http.Client _http;
  HeaderProvider _headers;
  final String Function() _keyGen;
  final EtagStore etags = EtagStore();

  set headerProvider(HeaderProvider p) => _headers = p;

  Uri buildUri(String path, [Map<String, Object?>? query]) {
    final p = path.startsWith('/api/') ? path : '$apiPrefix$path';
    final qs = <String, String>{};
    query?.forEach((k, v) {
      if (v != null && '$v'.isNotEmpty) qs[k] = '$v';
    });
    final s = qs.isEmpty ? '' : '?${Uri(queryParameters: qs).query}';
    final full = '$baseUrl$p$s';
    // baseUrl 이 비면(같은 origin) 상대 URI 를 페이지 기준으로 푼다
    return baseUrl.isEmpty ? Uri.base.resolve(full) : Uri.parse(full);
  }

  Future<ApiResponse> request(
    String method,
    String path, {
    Map<String, Object?>? query,
    Object? body,
    Uint8List? rawBody,
    String? contentType,
    String? idempotencyKey,
    String? ifMatch,
    String? etagFrom,
    String? accept,
    bool asBytes = false,
    Map<String, String>? headersOverride,
    Map<String, String>? extraHeaders, // 인증 머리에 더할 머리(tus Upload-Offset 등)
  }) async {
    final m = method.toUpperCase();
    final headers = <String, String>{
      'Accept': accept ?? 'application/json, application/problem+json',
      ...(headersOverride ?? _headers()),
      ...?extraHeaders,
    };
    Object? payload;
    if (rawBody != null) {
      payload = rawBody;
      if (contentType != null) headers['Content-Type'] = contentType;
    } else if (body != null) {
      payload = utf8.encode(jsonEncode(body));
      headers['Content-Type'] = 'application/json';
    }
    if (m == 'POST') headers['Idempotency-Key'] = idempotencyKey ?? _keyGen();
    if (m == 'PUT' || m == 'PATCH') {
      final tag = ifMatch ?? etags.get(etagFrom ?? path);
      if (tag != null) headers['If-Match'] = tag;
    } else if (ifMatch != null) {
      headers['If-Match'] = ifMatch;
    }
    final uri = buildUri(path, query);
    final req = http.Request(m, uri)..headers.addAll(headers);
    if (payload is List<int>) req.bodyBytes = payload;
    http.Response res;
    try {
      res = await http.Response.fromStream(await _http.send(req));
    } catch (e) {
      throw ProblemError({
        'status': 0,
        'code': 'NETWORK',
        'title': '서버에 연결할 수 없습니다',
        'detail': '백엔드($uri)에 연결하지 못했습니다. 서버가 실행 중인지, 네트워크가 되는지 확인하세요.',
      });
    }
    final h = {for (final e in res.headers.entries) e.key.toLowerCase(): e.value};
    final etag = h['etag'];
    if (etag != null && m != 'DELETE') {
      etags.set(path, etag);
      final loc = h['location'];
      if (loc != null) etags.set(loc.replaceFirst(RegExp(r'^.*/api/v1'), ''), etag);
    }
    final ct = h['content-type'] ?? '';
    if (res.statusCode >= 400) {
      Json problem = {'status': res.statusCode, 'title': res.reasonPhrase ?? 'HTTP ${res.statusCode}'};
      if (ct.contains('json') && res.bodyBytes.isNotEmpty) {
        try {
          final j = jsonDecode(utf8.decode(res.bodyBytes));
          if (j is Map) problem = {...problem, ...j.cast<String, dynamic>(), 'status': res.statusCode};
        } catch (_) {}
      }
      throw ProblemError(problem);
    }
    dynamic data;
    if (res.statusCode != 204 && res.bodyBytes.isNotEmpty) {
      if (asBytes) {
        data = res.bodyBytes;
      } else if (ct.contains('json')) {
        data = jsonDecode(utf8.decode(res.bodyBytes));
      } else if (ct.startsWith('text/')) {
        data = utf8.decode(res.bodyBytes, allowMalformed: true);
      } else {
        data = res.bodyBytes;
      }
    }
    return ApiResponse(
      data: data,
      status: res.statusCode,
      etag: etag,
      replayed: h['idempotent-replayed'] == 'true',
      headers: h,
      bytes: res.bodyBytes,
    );
  }

  Future<dynamic> get(String path, [Map<String, Object?>? query]) => request('GET', path, query: query).then((r) => r.data);
  Future<dynamic> post(String path, [Object? body, String? idempotencyKey, String? ifMatch]) =>
      request('POST', path, body: body ?? const <String, dynamic>{}, idempotencyKey: idempotencyKey, ifMatch: ifMatch)
          .then((r) => r.data);
  Future<dynamic> put(String path, Object? body, {String? ifMatch, String? etagFrom}) =>
      request('PUT', path, body: body, ifMatch: ifMatch, etagFrom: etagFrom).then((r) => r.data);
  Future<dynamic> patch(String path, Object? body, {String? ifMatch}) =>
      request('PATCH', path, body: body, ifMatch: ifMatch).then((r) => r.data);
  Future<dynamic> delete(String path) => request('DELETE', path).then((r) => r.data);

  /// 목록 응답: 배열이거나 PageResponse({content: [...]})
  Future<List<Json>> list(String path, [Map<String, Object?>? query]) async => asList(await get(path, query));
  Future<Json> obj(String path, [Map<String, Object?>? query]) async => asJson(await get(path, query));
}

/// 낙관적 잠금 버전 → ETag 문자열("v3")
String vTag(Object? version) => '"v$version"';

List<Json> asList(dynamic d) {
  if (d is List) return d.whereType<Map>().map((e) => e.cast<String, dynamic>()).toList();
  if (d is Map && d['content'] is List) return asList(d['content']);
  return const [];
}

Json asJson(dynamic d) => d is Map ? d.cast<String, dynamic>() : <String, dynamic>{};
