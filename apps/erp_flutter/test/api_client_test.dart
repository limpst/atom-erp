import 'dart:convert';

import 'package:erp_flutter/api/config.dart';
import 'package:erp_flutter/api/erp_api.dart';
import 'package:erp_flutter/api/http_client.dart';
import 'package:erp_flutter/api/models.dart';
import 'package:erp_flutter/api/module_apis.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

import 'helpers.dart';

void main() {
  group('API base URL', () {
    test('--dart-define 값이 있으면 그 값(끝 슬래시 제거)', () {
      expect(resolveApiBase(define: 'https://erp.example.com/', isWeb: true), 'https://erp.example.com');
    });
    test('web 기본 = 페이지와 같은 origin', () {
      expect(resolveApiBase(define: '', isWeb: true, pageUri: Uri.parse('https://erp.onrender.com/projects/1?x=1')), 'https://erp.onrender.com');
    });
    test('Android 기본 = 10.0.2.2:8081', () {
      expect(resolveApiBase(define: '', isWeb: false), 'http://10.0.2.2:8081');
    });
  });

  group('ApiClient', () {
    test('buildUri: /api/v1 접두 · 빈 쿼리 값 생략', () {
      final c = ApiClient(baseUrl: 'http://h:8081');
      expect(c.buildUri('/core/projects', {'status': null, 'q': '', 'size': 200}).toString(), 'http://h:8081/api/v1/core/projects?size=200');
      expect(c.buildUri('/api/v1/x').toString(), 'http://h:8081/api/v1/x');
    });

    test('POST 에 Idempotency-Key, 인증 헤더(dev) 를 붙인다', () async {
      final s = FakeServer();
      final c = ApiClient(baseUrl: 'http://t', httpClient: s.client, headers: () => {'X-Actor-Id': 'a1', 'X-Roles': 'PM,ENG'}, keyGen: () => 'k-1');
      await c.post('/fld/rounds', {'x': 1});
      final r = s.requests.single;
      expect(r.headers['Idempotency-Key'], 'k-1');
      expect(r.headers['X-Actor-Id'], 'a1');
      expect(r.headers['X-Roles'], 'PM,ENG');
      expect(r.headers['Content-Type'], startsWith('application/json'));
      expect(jsonDecode(r.body), {'x': 1});
    });

    test('호출자가 준 멱등 키는 재시도 때 그대로', () async {
      final s = FakeServer();
      final c = s.api();
      await c.post('/a', {}, 'same');
      await c.post('/a', {}, 'same');
      expect(s.requests.map((r) => r.headers['Idempotency-Key']).toSet(), {'same'});
    });

    test('GET 응답 ETag → 같은 경로 PUT 에 If-Match 자동', () async {
      final s = FakeServer();
      s.on('GET', '/api/v1/rpt/revisions/r1', (_) => http.Response('{"id":"r1"}', 200, headers: {'content-type': 'application/json', 'etag': '"v7"'}));
      final c = s.api();
      await c.get('/rpt/revisions/r1');
      await c.put('/rpt/revisions/r1/grade/decision', {'finalGrade': 'C'}, etagFrom: '/rpt/revisions/r1');
      expect(s.calls('PUT', '/api/v1/rpt/revisions/r1/grade/decision').single.headers['If-Match'], '"v7"');
    });

    test('상태 전이 POST 는 명시한 If-Match(버전)만 보낸다', () async {
      final s = FakeServer();
      await ErpApi(s.api()).sal.move({'id': 'o1', 'version': 3}, {'toStage': 'QUALIFYING'});
      final r = s.calls('POST', '/api/v1/sal/opportunities/o1:move').single;
      expect(r.headers['If-Match'], '"v3"');
    });

    test('problem+json → ProblemError(code · status · detail)', () async {
      final s = FakeServer();
      s.on('POST', '/api/v1/sal/opportunities/o1:move', (_) => problem(409, 'SAL-409-001', '허용되지 않는 단계 이동'));
      final c = s.api();
      await expectLater(
        c.post('/sal/opportunities/o1:move', {}),
        throwsA(isA<ProblemError>().having((e) => e.status, 'status', 409).having((e) => e.code, 'code', 'SAL-409-001').having((e) => e.detail, 'detail', '허용되지 않는 단계 이동')),
      );
    });

    test('네트워크 오류 → status 0 · code NETWORK', () async {
      final c = ApiClient(baseUrl: 'http://t', httpClient: MockClient((_) async => throw http.ClientException('down')));
      await expectLater(c.get('/x'), throwsA(isA<ProblemError>().having((e) => e.status, 'status', 0).having((e) => e.code, 'code', 'NETWORK')));
    });

    test('UTF-8 한글 응답 · 204 빈 본문', () async {
      final s = FakeServer();
      s.json('GET', '/api/v1/k', {'name': '(합성) 한빛타워'});
      s.on('DELETE', '/api/v1/aip/jobs/j1', (_) => http.Response('', 204));
      final c = s.api();
      expect((await c.get('/k'))['name'], '(합성) 한빛타워');
      expect(await c.delete('/aip/jobs/j1'), isNull);
    });

    test('Idempotent-Replayed 헤더 → replayed', () async {
      final s = FakeServer();
      s.on('PUT', '/api/v1/dem/daily-logs/w1/2026-11-29',
          (_) => http.Response('{"id":"l1","status":"SUBMITTED"}', 200, headers: {'content-type': 'application/json', 'idempotent-replayed': 'true'}));
      final r = await ErpApi(s.api()).dem.upsertLog('w1', '2026-11-29', {'clientOpId': 'c1'});
      expect(r['replayed'], true);
      expect(r['httpStatus'], 200);
    });
  });

  group('직렬화', () {
    test('asList: 배열 · PageResponse 모두', () {
      expect(asList([{'a': 1}]).single['a'], 1);
      expect(asList({'content': [{'a': 2}], 'page': 0}).single['a'], 2);
      expect(asList(null), isEmpty);
    });

    test('PageResponse.fromJson', () {
      final p = PageResponse.fromJson({'content': [{'id': 'c1', 'clientNo': 'C-1', 'name': '고객', 'clientType': 'PUBLIC'}], 'page': 1, 'size': 20, 'totalElements': 21, 'totalPages': 2}, Client.fromJson);
      expect(p.content.single.name, '고객');
      expect(p.totalPages, 2);
    });

    test('Project fromJson ↔ toJson', () {
      final j = {
        'id': 'p1', 'projectNo': 'PRJ-2026-0001', 'name': '(합성) 정밀점검', 'serviceType': 'PRECISE_DIAG', 'clientId': 'c1',
        'status': 'IN_PROGRESS', 'startDate': '2026-01-01', 'endDate': null, 'contractAmount': 120000000, 'currency': 'KRW', 'pmId': null, 'version': 2,
      };
      final p = Project.fromJson(j);
      expect(p.projectNo, 'PRJ-2026-0001');
      expect(p.contractAmount, 120000000);
      expect(p.toJson(), j);
    });

    test('CreateProjectRequest 는 null 칸을 보내지 않는다', () {
      expect(CreateProjectRequest(name: 'n', serviceType: 'PRECISE_DIAG', clientId: 'c').toJson(), {'name': 'n', 'serviceType': 'PRECISE_DIAG', 'clientId': 'c'});
    });

    test('CoreApi.projects 는 목록 · Page 둘 다 읽는다', () async {
      final s = FakeServer();
      s.json('GET', '/api/v1/core/projects', {
        'content': [
          {'id': 'p1', 'projectNo': 'PRJ-1', 'name': 'A', 'serviceType': 'X', 'clientId': 'c', 'status': 'PLANNED'}
        ]
      });
      final ps = await ErpApi(s.api()).core.projects(status: 'PLANNED');
      expect(ps.single.id, 'p1');
      expect(s.requests.single.url.queryParameters['status'], 'PLANNED');
    });

    test('FCD 명세서 업로드 = multipart/form-data(file)', () async {
      final s = FakeServer();
      await ErpApi(s.api()).fcd.uploadStatement('명세서.csv', utf8.encode('a,b\n1,2'));
      final r = s.calls('POST', '/api/v1/fcd/imports').single;
      expect(r.headers['Content-Type'], startsWith('multipart/form-data; boundary='));
      expect(utf8.decode(r.bodyBytes), contains('name="file"; filename="명세서.csv"'));
    });

    test('AIP 감사 행은 해시 · 메타만 남긴다', () {
      final row = AipApi.auditHashesOnly({'job_id': 'j', 'input_sha256': 'h', 'prompt_text': '원문', 'output_text': '결과'});
      expect(row.containsKey('prompt_text'), isFalse);
      expect(row['input_sha256'], 'h');
    });
  });
}
