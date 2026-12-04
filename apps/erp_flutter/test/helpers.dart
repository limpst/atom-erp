import 'dart:convert';

import 'package:erp_flutter/api/http_client.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// 가짜 서버: "METHOD /api/v1/path" → 응답. 등록 안 된 GET 은 [], POST 는 {} (200).
class FakeServer {
  final routes = <String, Object? Function(http.Request r)>{};
  final requests = <http.Request>[];
  bool offline = false;

  void on(String method, String path, Object? Function(http.Request r) body) => routes['$method $path'] = body;
  void json(String method, String path, Object? data) => on(method, path, (_) => data);

  late final MockClient client = MockClient((req) async {
    requests.add(req);
    if (offline) throw http.ClientException('offline');
    final h = routes['${req.method} ${req.url.path}'];
    Object? data;
    if (h != null) {
      data = h(req);
    } else {
      data = req.method == 'GET' ? <dynamic>[] : <String, dynamic>{};
    }
    if (data is http.Response) return data;
    return http.Response.bytes(utf8.encode(jsonEncode(data)), 200, headers: {'content-type': 'application/json; charset=utf-8'});
  });

  ApiClient api() => ApiClient(baseUrl: 'http://erp.test', httpClient: client);

  List<http.Request> calls(String method, String path) => requests.where((r) => r.method == method && r.url.path == path).toList();
}

http.Response problem(int status, String code, String detail) => http.Response.bytes(
      utf8.encode(jsonEncode({'type': 'about:blank', 'title': 'Conflict', 'status': status, 'code': code, 'detail': detail})),
      status,
      headers: {'content-type': 'application/problem+json'},
    );
