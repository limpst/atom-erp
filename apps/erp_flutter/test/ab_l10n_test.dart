import 'dart:convert';
import 'dart:io';

import 'package:erp_flutter/api/erp_api.dart';
import 'package:erp_flutter/api/i18n_fx_api.dart';
import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/locale_state.dart';
import 'package:erp_flutter/app/nav.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/cst/cst_billing_api.dart';
import 'package:erp_flutter/features/cst/cst_fx_pages.dart';
import 'package:erp_flutter/features/fcd/fcd_pages.dart';
import 'package:erp_flutter/features/qar/ai_review_page.dart';
import 'package:erp_flutter/features/rpt/rpt_i18n_panel.dart';
import 'package:erp_flutter/l10n/l10n.dart';
import 'package:erp_flutter/widgets/line_chart.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../tool/count_ko_literals.dart';
import 'helpers.dart';

/// 묶음 AB(2026-12-04): 화면 다국어 2차 — rpt · qar · cst(/cst/fx-account-mappings 제외) · fcd · inbox 화면 · "내 할 일" 출처 이름 ·
/// 환산 평가 상태 이름 · auth 오류 문구. 키 일치 · 남은 한국어 리터럴 · 세 언어 × 360/1280 px 렌더 · 입력 대화상자 360 px · ko 결과 불변.
Map<String, dynamic> _arb(String lang) => (jsonDecode(File('lib/l10n/app_$lang.arb').readAsStringSync()) as Map).cast<String, dynamic>();

Iterable<String> _keys(Map<String, dynamic> arb) => arb.keys.where((k) => !k.startsWith('@'));

/// 접두사 → 키 수 하한(묶음 AB 뒤). 다른 작업자가 같은 접두사로 키를 더할 수 있으므로 하한만 본다.
/// rpt 123(rptQarAiReviewButton 포함) · qar 97 · cst 261(묶음 T 128 포함) · fcd 115 · inbox 54(묶음 W 7 포함) · auth 11(authChecking 포함)
const _prefixMin = <String, int>{'rpt': 123, 'qar': 97, 'cst': 261, 'fcd': 115, 'inbox': 54, 'auth': 11};

/// 파일 · 폴더 → 남은 한국어 리터럴 상한. 남은 것은 서버에 저장되는 합성 기본값뿐(docs/I18N.md).
const _literalCap = <String, int>{
  'lib/features/rpt': 2, // 새 보고서 기본 제목 · 납품 받는 사람(합성 자료, 서버 저장)
  'lib/features/qar': 0,
  'lib/features/fcd': 0,
  'lib/features/inbox': 0,
  'lib/features/cst/cst_pages.dart': 0,
  'lib/features/cst/cst_fx_pages.dart': 0,
  'lib/features/cst/cst_billing_api.dart': 0,
  'lib/features/cst/cst_receivables_page.dart': 0,
  'lib/features/cst/cst_dunning_page.dart': 0,
  'lib/api/erp_api.dart': 0,
  'lib/api/i18n_fx_api.dart': 0,
  'lib/api/tus_client.dart': 0,
  'lib/auth/auth_state.dart': 0,
  'lib/auth/oidc.dart': 0,
  'lib/auth/oidc_native.dart': 0,
};

const _allRoles = ['EXEC', 'SALES', 'PM', 'ENG', 'QA', 'ADMIN', 'LABELER', 'SYSADMIN', 'EMPLOYEE', 'FIN', 'AUDITOR'];
const _me = '00000000-0000-7000-8000-000000000009';

/// 합성 자료(실제 회사 · 개인 정보 아님). en · vi 화면 한글 검사를 위해 영어로 둔다.
FakeServer _server() {
  final s = FakeServer();
  final data = <String, Object?>{
    '/api/v1/core/projects': [
      {'id': 'p1', 'projectNo': 'PRJ-2026-0001', 'name': 'Synthetic project', 'serviceType': 'PRECISE_DIAG', 'clientId': 'c1', 'status': 'IN_PROGRESS', 'contractAmount': 50000000, 'version': 1},
    ],
    // RPT · QAR
    '/api/v1/rpt/reports': [
      {'id': 'r1', 'title': 'Synthetic report', 'reportType': 'RT_PRC', 'inspectionDate': '2026-11-30', 'status': 'COMPOSING', 'currentRev': 1, 'templateVersion': {'semver': '1.0.0'}},
    ],
    '/api/v1/rpt/reports/r1': {
      'id': 'r1', 'title': 'Synthetic report', 'reportType': 'RT_PRC', 'inspectionDate': '2026-11-30', 'status': 'COMPOSING', 'currentRev': 1, 'currentRevisionId': 'rv1',
      'revisions': [{'id': 'rv1', 'revNo': 1, 'status': 'COMPOSING'}],
    },
    '/api/v1/rpt/revisions/rv1': {'id': 'rv1', 'revNo': 1, 'status': 'COMPOSING', 'pageCount': 12, 'language': 'ko', 'snapshotId': 's1', 'contentHash': 'abcdef0123456789abcdef', 'changeNote': 'synthetic'},
    '/api/v1/rpt/revisions/rv1/grade': {
      'computedGrade': 'B', 'finalGrade': null, 'weightedScore': 0.8123,
      'members': [
        {'buildingCode': 'B1', 'floorCode': '1F', 'memberType': 'COLUMN', 'count': 4, 'rating': 'B', 'score': 0.8, 'weight': 0.5,
         'evidence': [{'indicator': 'crack_width_mm', 'value': 0.3, 'unit': 'mm', 'rating': 'B'}]},
      ],
    },
    '/api/v1/rpt/revisions/rv1/sections': [
      {'orderNo': 1, 'title': 'Overview', 'sectionKey': 'ch1', 'source': 'AUTO', 'version': 1, 'blocks': [
        {'kind': 'TABLE', 'data': {'rows': [1, 2]}, 'source': 'AUTO', 'locked': true},
        {'kind': 'PARA', 'text': 'Synthetic paragraph', 'source': 'AUTO'},
      ]},
    ],
    '/api/v1/rpt/glossaries': [
      {'language': 'ko', 'name': 'Korean', 'glossaryVersion': '1.0', 'reviewStatus': 'SOURCE', 'missingKeys': 0},
      {'language': 'en', 'name': 'English', 'glossaryVersion': '1.0', 'reviewStatus': 'NEEDS_REVIEW', 'missingKeys': 2},
    ],
    '/api/v1/rpt/glossaries/ko': {'language': 'ko', 'name': 'Korean', 'glossaryVersion': '1.0', 'review': {'status': 'SOURCE'}, 'missingKeys': [], 'sections': {'ch1': 'Overview'}, 'grades': {'A': 'A'}},
    '/api/v1/rpt/glossaries/en': {'language': 'en', 'name': 'English', 'glossaryVersion': '1.0', 'review': {'status': 'NEEDS_REVIEW'}, 'fallback': 'ko', 'missingKeys': ['x'], 'sections': {'ch1': 'Overview'}, 'grades': {'A': 'A'}},
    '/api/v1/qar/reviews': [
      {'id': 'q1', 'status': 'QA_REVIEWING', 'currentRound': 1, 'version': 3, 'round': {'id': 'rd1', 'aiStatus': 'DONE', 'assignments': []}},
    ],
    '/api/v1/qar/rounds/rd1/checklist': {
      'template': 'T1', 'roundId': 'rd1', 'missingSelf': [], 'missingQa': ['1'],
      'items': [{'itemNo': 1, 'itemId': 'i1', 'category': 'General', 'question': 'Synthetic question', 'criticality': 'HIGH', 'self': {'answer': 'PASS'}, 'qa': {}}],
    },
    '/api/v1/qar/rounds/rd1/ai-review': {
      'reviewId': 'q1', 'reviewStatus': 'QA_REVIEWING', 'roundId': 'rd1', 'roundNo': 1, 'currentRound': true, 'aiStatus': 'DONE', 'canDecide': true, 'canRerun': true, 'activeJob': true,
      'summary': {'total': 2, 'open': 1, 'adopted': 1, 'dismissed': 0, 'bySeverity': {'MAJOR': 1, 'MINOR': 1}, 'hiddenByGuard': {'QUOTE_NOT_FOUND': 1, 'DATA_MISMATCH': 2}},
      'jobs': [
        {'id': 'j1', 'status': 'DONE', 'requestedBy': 'AUTO', 'createdAt': '2026-12-01T00:00:00Z', 'findingCount': 3},
        {'id': 'j2', 'status': 'TIMEOUT', 'requestedBy': 'QA', 'createdAt': '2026-12-02T00:00:00Z', 'rerunReason': 'synthetic', 'error': 'timeout'},
      ],
      'findings': [
        {'id': 'f1', 'category': 'NUM_MISMATCH', 'severitySuggested': 'MAJOR', 'status': 'OPEN', 'model': 'gemma-synthetic', 'statement': 'Synthetic statement one',
         'citations': [
           {'kind': 'report', 'blockId': 'b1', 'quote': 'four defects', 'sectionKey': 'ch7', 'sectionTitle': 'Opinion',
            'blockText': 'In this inspection four defects were surveyed. See the table.', 'matchStart': 19, 'matchEnd': 31},
           {'kind': 'data', 'ref': 'quantityTable[0].count', 'claimed': '2', 'actual': '3', 'matches': false},
         ],
         'notes': []},
        {'id': 'f2', 'category': 'MISSING_EVIDENCE', 'severitySuggested': 'MINOR', 'status': 'DISMISSED', 'dismissReason': 'ALREADY_FIXED', 'model': 'gemma-synthetic',
         'statement': 'Synthetic statement two',
         'citations': [{'kind': 'report', 'blockId': 'b2', 'quote': 'grade C', 'sectionKey': 'ch6', 'blockText': null}],
         'notes': [{'id': 'n1', 'body': 'synthetic note', 'createdAt': '2026-12-02T00:00:00Z'}]},
      ],
    },
    '/api/v1/qar/rounds/rd1/autocheck-results': {
      'ruleVersion': 'v1', 'blocking': 0, 'warning': 1, 'info': 0,
      'results': [{'ruleId': 'R1', 'severity': 'WARNING', 'message': 'synthetic', 'expected': '1', 'actual': '2'}],
    },
    '/api/v1/qar/inbox/assignments': [
      {'reviewId': 'q1', 'stepCode': 'QA_REVIEW', 'reportType': 'RT_PRC', 'status': 'QA_REVIEWING', 'roundNo': 1, 'revNo': 1, 'assignedAt': '2026-12-01T00:00:00Z', 'dueAt': '2026-12-05T00:00:00Z'},
    ],
    // FCD
    '/api/v1/fcd/cases': [
      {'id': 'c1', 'case_no': 'FCD-2026-0001', 'status': 'OPEN', 'grade': 'EXPLAIN', 'score': 72.5, 'subject_employee_id': _me, 'due_on': '2026-12-10', 'audit_sample': true},
    ],
    '/api/v1/fcd/cases/c1': {
      'id': 'c1', 'case_no': 'FCD-2026-0001', 'status': 'OPEN', 'grade': 'EXPLAIN', 'subject_employee_id': _me, 'opened_reason': 'synthetic', 'opened_at': '2026-12-01T00:00:00Z',
      'suspension_candidate': false, 'txnIds': ['t1'], 'history': [{'at': '2026-12-01T00:00:00Z', 'event': 'OPENED', 'to_status': 'OPEN', 'actor_id': 'x', 'note': 'synthetic'}],
    },
    '/api/v1/fcd/transactions': [
      {'id': 't1', 'approved_at': '2026-11-30T03:00:00Z', 'merchant_name': 'Synthetic shop', 'amount_krw': 120000, 'masked_no': '1234-56**-****-7890', 'risk_score': 72, 'risk_grade': 'EXPLAIN'},
    ],
    '/api/v1/fcd/imports': [
      {'id': 'b1', 'filename': 'synthetic.csv', 'channel': 'UPLOAD', 'status': 'VALIDATED', 'file_kind': 'CSV', 'detected_encoding': 'UTF-8', 'rows_total': 10, 'rows_error': 1, 'profile_code': 'P1', 'uploaded_at': '2026-12-01T00:00:00Z'},
    ],
    '/api/v1/fcd/dedup-candidates': [
      {'id': 'd1', 'txn_id': 't1', 'new_txn_id': 't2', 'score': 0.91, 'features': 'amount', 'decision': null, 'created_at': '2026-12-01T00:00:00Z'},
    ],
    '/api/v1/fcd/rule-sets': [
      {'version': '2026.1', 'name': 'Synthetic rules', 'effective_from': '2026-01-01', 'status': 'DRAFT', 'authored_by': 'someone', 'sha256': 'abcdef0123456789', 'source': 'YAML'},
    ],
    '/api/v1/fcd/cards': [
      {'card_company': 'Synthetic Card', 'masked_no': '1234-56**-****-7890', 'alias': 'Field', 'card_type': 'CORPORATE', 'holder_employee_id': 'x', 'dept': 'Ops',
       'limit_per_txn': 1000000, 'limit_daily': 3000000, 'limit_monthly': 10000000, 'status': 'ACTIVE', 'deactivation_flag': true, 'deactivation_reason': 'synthetic'},
    ],
    // CST
    '/api/v1/cst/periods': [
      {'period_ym': '202611', 'status': 'CLOSED', 'hrq_closed_at': '2026-12-01T00:00:00Z', 'recon_status': 'MATCHED', 'hrq_total_mandays': 10, 'cst_total_mandays': 10, 'diff_mandays': 0, 'closed_at': '2026-12-02T00:00:00Z'},
    ],
    '/api/v1/cst/projects/p1/evm/snapshots': [
      {'asOf': '2026-11-01', 'pv': 100, 'ev': 90, 'ac': 80, 'spi': 0.9, 'cpi': 1.1},
      {'asOf': '2026-11-08', 'pv': 200, 'ev': 190, 'ac': 170, 'spi': 0.95, 'cpi': 1.12},
    ],
    '/api/v1/cst/currencies': [
      {'code': 'KRW', 'name': 'Won', 'minorDigits': 0},
      {'code': 'USD', 'name': 'US Dollar', 'minorDigits': 2},
    ],
    '/api/v1/cst/fx-rates': [
      {'currency': 'USD', 'rateDate': '2026-12-01', 'krwPerUnit': '1390.25', 'source': 'manual', 'superseded': true, 'enteredAt': '2026-12-01T00:00:00Z'},
      {'currency': 'USD', 'rateDate': '2026-12-01', 'krwPerUnit': '1391.00', 'source': 'manual', 'supersedes': 'x', 'enteredAt': '2026-12-01T01:00:00Z'},
    ],
    '/api/v1/cst/projects/p1/currency-view': {
      'contractCurrency': 'USD', 'basis': 'ACTUAL',
      'profitabilityKrw': {'contract': 1390250, 'bac': 1000000, 'ac': 500000, 'margin': 390250, 'marginPct': 28.07, 'fxRevaluation': 1000, 'marginAfterFx': 391250},
      'profitabilityOrig': {'contract': 1000, 'bac': 720, 'ac': 360, 'margin': 280, 'marginPct': 28},
      'valuationRate': {'krwPerUnit': '1400', 'rateDate': '2026-12-01', 'staleDays': 3},
      'contractRevaluation': {'contractKrwAtContract': 1390250, 'contractKrwAtValuation': 1400000, 'differenceKrw': 9750, 'recordedKrw': 9750},
      'actualByCurrency': [{'currency': 'USD', 'origAmount': 360, 'amountKrw': 500000, 'rows': 2}],
      'evm': {'acBasis': 'ACTUAL', 'budgetRevNo': 1, 'level': 'GREEN', 'krw': {'pv': 100, 'ev': 90}, 'orig': {'pv': 1, 'ev': 1}, 'indices': {'cpi': 1.1, 'spi': 0.9}},
    },
    '/api/v1/cst/projects/p1/budget-revisions': [
      {'revNo': 1, 'status': 'DRAFT', 'contractCurrency': 'USD', 'contractAmountOrig': 1000, 'contractAmountKrw': 1390250, 'contractFxRate': '1390.25', 'contractFxDate': '2026-12-01'},
    ],
    '/api/v1/cst/fx-revaluations': [
      {'valuationDate': '2026-11-30', 'projectNo': 'PRJ-2026-0001', 'currency': 'USD', 'contractAmountOrig': 1000, 'contractAmountKrw': 1390250, 'valuationFxRate': '1400',
       'valuationRateDate': '2026-11-30', 'differenceKrw': 9750, 'deltaKrw': 9750, 'trigger': 'PERIOD_CLOSE'},
    ],
    // 내 할 일 출처(예전 9개 중 일부)
    '/api/v1/sal/inbox/discount-approvals': [
      {'estimateId': 'e1', 'estimateNo': 'EST-1', 'versionNo': 2, 'discountRate': 0.12, 'discountLimit': 0.1, 'opportunityTitle': 'Synthetic opportunity', 'opportunityId': 'o1', 'requestedAt': '2026-11-29T01:00:00Z'},
    ],
    '/api/v1/cst/inbox/budget-approvals': [
      {'revisionId': 'b1', 'revNo': 0, 'status': 'SUBMITTED', 'bacKrw': 15543260, 'expectedMarginPct': 59.03, 'projectId': 'p1', 'requestedAt': '2026-11-30T01:00:00Z'},
    ],
  };
  for (final MapEntry(key: path, value: v) in data.entries) {
    s.json('GET', path, v);
  }
  return s;
}

/// 대상 화면(경로). 탭이 있는 화면은 탭을 눌러 본다.
const _routes = [
  '/reports', '/reports/r1', '/reports/r1/revisions/rv1', '/rpt/glossary',
  '/qar/ai-review', '/qar/rounds/rd1/ai-review',
  '/fcd/cases', '/fcd/imports', '/fcd/rulesets', '/fcd/cards',
  '/cst/periods', '/cst/ledger', '/cst/fx-rates', '/cst/receivables?asOf=2026-11-30', '/cst/dunning?asOf=2026-11-30',
  '/inbox',
];

Future<void> _settle(WidgetTester t) async {
  for (var i = 0; i < 20; i++) {
    await t.pump(const Duration(milliseconds: 100));
  }
}

List<String> _renderedTexts(WidgetTester t) => [
      for (final w in t.widgetList<RichText>(find.byType(RichText))) w.text.toPlainText(),
      for (final w in t.widgetList<EditableText>(find.byType(EditableText))) w.controller.text,
    ];

/// 데이터라 번역하지 않는 한글(합성 dev 사용자 이름 · 메모) + 아직 번역 키가 없는 nav 항목(다른 작업자 화면, 예: /cst/fx-account-mappings)
final _dataTexts = {
  for (final u in devUsers) ...[u.name, if (u.note != null) u.note!, if (u.clientName != null) u.clientName!],
  for (final g in nav)
    for (final i in g.items)
      if (navItemLabelOrNull(koStrings, i) == null) i.label,
};

Future<void> _open(WidgetTester t, String lang, String route, {double w = 1280, double h = 1000}) async {
  final store = MemoryStore()..data[LocaleState.key] = lang;
  store.data[AuthState.devKey] = jsonEncode(const Session(actorId: _me, name: 'All roles', roles: _allRoles).toJson());
  t.view.physicalSize = Size(w, h);
  t.view.devicePixelRatio = 1;
  final deps = AppDeps.create(store: store, client: _server().api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(key: ValueKey('$lang$route$w'), deps: deps, initialRoute: route));
  await _settle(t);
}

void main() {
  tearDown(() => AppLocale.set(const Locale('ko'), rebuild: false));

  group('AB ARB 키', () {
    final ko = _arb('ko'), en = _arb('en'), vi = _arb('vi');

    test('ko = en = vi 키 · 접두사별 키 수 하한 · ko description · en/vi NEEDS_REVIEW · en/vi 에 한글 없음', () {
      expect(_keys(en).toSet(), _keys(ko).toSet());
      expect(_keys(vi).toSet(), _keys(ko).toSet());
      for (final MapEntry(key: p, value: n) in _prefixMin.entries) {
        final keys = _keys(ko).where((k) => k.startsWith(p) && k.length > p.length && k[p.length].toUpperCase() == k[p.length]).toList();
        expect(keys.length, greaterThanOrEqualTo(n), reason: '$p… 키 수');
        for (final k in keys) {
          expect((ko['@$k'] as Map)['description'], isNotEmpty, reason: k);
          for (final (lang, arb) in [('en', en), ('vi', vi)]) {
            expect(arb[k], isA<String>(), reason: '$lang $k');
            expect((arb['@$k'] as Map)['x-review'], isIn(['NEEDS_REVIEW', 'REVIEWED']), reason: '$lang $k'); // 검수 도구(tool/l10n_review.dart)가 REVIEWED 로 바꾼다
            // 보고서 언어 이름(ru 는 러시아어 그대로) 외에는 한글이 없어야 한다
            expect(RegExp('[가-힣]').hasMatch(arb[k] as String), isFalse, reason: '$lang $k 에 한글이 남음: ${arb[k]}');
          }
        }
      }
    });

    test('기술 용어 · 코드는 en · vi 에도 그대로', () {
      const terms = ['QAR', 'QA', 'AI', 'PM', 'ENG', 'ADMIN', 'SYSADMIN', 'EVM', 'HWPX', 'DXF', 'CSV', 'YAML', 'OIDC', 'KRW', 'USD', 'VND', 'KGS', 'HRQ', 'CST',
        'BLOCKING', '4-eyes', 'If-Match', 'WBS', 'ISO 4217', 'BAC', 'SPI', 'CPI', 'PV', 'EV', 'AC', 'HALF_UP', 'SELF_CHECK', 'IN_REVIEW', 'COMPOSING', 'REVIEWED'];
      for (final k in _keys(ko).where((k) => _prefixMin.keys.any(k.startsWith))) {
        for (final term in terms) {
          final re = RegExp('(?<![A-Za-z])${RegExp.escape(term)}(?![A-Za-z])');
          if (!re.hasMatch(ko[k] as String)) continue;
          expect(re.hasMatch(en[k] as String), isTrue, reason: 'en $k 에 $term 없음: ${en[k]}');
          expect(re.hasMatch(vi[k] as String), isTrue, reason: 'vi $k 에 $term 없음: ${vi[k]}');
        }
      }
    });

    test('묶음 Y2 가 줄였던 hrq vi 범례를 원래 번역으로(범례가 줄바꿈되므로)', () {
      expect(vi['hrqSwDisabledRatioPct'], 'Tỷ lệ khuyết tật (%)');
      expect(vi['hrqSwSevereSharePct'], 'Tỷ lệ nặng (%)');
    });
  });

  group('남은 한국어 리터럴(tool/count_ko_literals.dart)', () {
    test('파일 · 폴더별 상한을 넘지 않는다', () {
      for (final MapEntry(key: path, value: cap) in _literalCap.entries) {
        expect(countKoLiterals(path), lessThanOrEqualTo(cap), reason: '$path — 새 화면 문구는 ARB 로(docs/I18N.md)');
      }
    });
  });

  group('ko 결과는 예전 그대로 · en/vi 는 번역(context 없는 표 · 함수)', () {
    test('코드 라벨 표: ko 값 · 키 순서 = 예전 const 표', () {
      expect(qarSeverityLabel, {'CRITICAL': '치명', 'MAJOR': '중대', 'MINOR': '경미', 'INFO': '참고'});
      expect(qarAiStatusLabel, {'OPEN': '미결정', 'ADOPTED': '수락(코멘트 생성)', 'DISMISSED': '기각'});
      expect(qarDismissReasonLabel, {'FALSE_POSITIVE': '오탐', 'NOT_IMPORTANT': '중요하지 않음', 'ALREADY_FIXED': '이미 고침'});
      expect(qarAiJobStatusLabel, {'QUEUED': '대기', 'RUNNING': '실행 중', 'DONE': '완료', 'TIMEOUT': '시간 초과', 'FAILED': '실패'});
      expect(qarAiCategoryLabel.values.toList(), ['수치 불일치(물량표 · 본문)', '근거 누락(등급 근거 등)', '논리 비약', '위험 표현', '누락 항목']);
      expect(qarGuardReasonLabel['QUOTE_NOT_FOUND'], '인용문이 원문에 없음');
      expect(qarGuardReasonLabel.length, 9);
      expect(fxCostElements.keys.toList(), ['SUBCONTRACT', 'TRAVEL', 'LODGING', 'VEHICLE', 'EQUIP_USE', 'MATERIAL_TEST', 'DRONE', 'PRINTING', 'OTHER']);
      expect(fxCostElements.values.toList(), ['외주(현지)', '여비', '숙박', '차량', '장비 사용', '재료 시험', '드론', '인쇄', '기타']);
      expect(rptLocaleLabel, {'ko': '한국어', 'en': 'English', 'vi': 'Tiếng Việt', 'ru': 'Русский (틀만)'});
      expect([for (final s in ['SOURCE', 'REVIEWED', 'NEEDS_REVIEW', 'SKELETON', 'X']) glossaryStatusLabel(s)], ['기준 언어', '검수 완료', '검수 필요', '틀만(영어로 대체)', 'X']);
      expect(revaluationStatusLabel, {
        'POSTED': '기록',
        'UNCHANGED': '이미 평가(같은 날)',
        'SKIPPED_EARLIER': '건너뜀(이전 평가일보다 이름)',
        'SKIPPED_NO_RATE': '건너뜀(환율 없음)',
        'NOT_FOREIGN': '외화 계약 아님',
      });
      expect(fcdImportCsvHeader, ['id', '파일', '채널', '상태', '형식', '인코딩', '행', '오류', '프로파일', '업로드']);
    });

    test('en · vi 에서는 번역(한글 없음)', () {
      for (final lang in ['en', 'vi']) {
        AppLocale.set(Locale(lang), rebuild: false);
        final all = [
          ...qarSeverityLabel.values, ...qarAiStatusLabel.values, ...qarDismissReasonLabel.values, ...qarAiJobStatusLabel.values,
          ...qarAiCategoryLabel.values, ...qarGuardReasonLabel.values, ...fxCostElements.values, ...rptLocaleLabel.values,
          ...revaluationStatusLabel.values, ...fcdImportCsvHeader, glossaryStatusLabel('SKELETON'),
          revaluationSummary({'valuationDate': '2026-11-30', 'results': [{'status': 'POSTED'}, {'status': 'UNCHANGED'}, {'status': 'SKIPPED_NO_RATE'}]}),
        ];
        for (final v in all) {
          expect(RegExp('[가-힣]').hasMatch(v), isFalse, reason: '$lang: $v');
        }
      }
      AppLocale.set(const Locale('en'), rebuild: false);
      expect(revaluationSummary({'valuationDate': '2026-11-30', 'results': [{'status': 'POSTED'}, {'status': 'POSTED'}, {'status': 'UNCHANGED'}, {'status': 'SKIPPED_NO_RATE'}]}),
          'Valuation date 2026-11-30 — recorded 2 · already valued 1 · skipped 1');
      expect(rptLocaleLabel['ko'], 'Korean');
    });

    test('ko 요약 문장은 예전과 같다', () {
      expect(revaluationSummary({'valuationDate': '2026-11-30', 'results': [{'status': 'POSTED'}, {'status': 'POSTED'}, {'status': 'UNCHANGED'}, {'status': 'SKIPPED_NO_RATE'}]}),
          '평가일 2026-11-30 — 기록 2 · 이미 평가 1 · 건너뜀 1');
    });

    test('내 할 일 예전 출처 9개: ko 이름 · 문구 그대로, en 은 번역', () async {
      const koNames = {
        'sal-discount': '견적 할인 승인', 'cst-budget': '실행예산 결재', 'cst-rate': '표준 노임 단가 승인', 'hrq-timesheet': '타임시트 승인',
        'qar-assignment': 'QAR 검토 배정', 'fcd-ruleset': '탐지 룰셋 승인(4-eyes)', 'fcd-case': '법인카드 건', 'aip-promotion': 'AI 모델 승격 승인', 'dem': '감리 정정 · 리비전',
      };
      for (final MapEntry(key: id, value: name) in koNames.entries) {
        expect(inboxSources.firstWhere((s) => s.id == id).label, name, reason: id);
      }
      final s = FakeServer()
        ..json('GET', '/api/v1/qar/inbox/assignments', [
          {'assignmentId': 'a1', 'stepCode': 'FINAL_APPROVAL', 'reportType': 'RT_PRC', 'reportId': 'r1', 'roundNo': 2, 'revNo': 3, 'dueAt': '2026-12-05T09:00:00', 'assignedAt': null},
        ])
        ..json('GET', '/api/v1/fcd/rule-sets', [
          {'version': '2026.1', 'status': 'DRAFT', 'authored_by': 'x', 'effective_from': '2026-01-01'},
        ]);
      final api = ErpApi(s.api());
      final q = (await inboxSources.firstWhere((x) => x.id == 'qar-assignment').fetch(api, 'me', ['QA'])).single;
      expect(q.kind, '최종 승인');
      expect(q.title, 'RT_PRC 보고서 최종 승인 (라운드 2 · Rev.3)');
      expect(q.detail, '기한 2026-12-05 09:00:00');
      final rs = (await inboxSources.firstWhere((x) => x.id == 'fcd-ruleset').fetch(api, 'me', ['AUDITOR'])).single;
      expect((rs.kind, rs.title, rs.detail), ('룰셋 승인', '룰셋 2026.1 승인', '2026-01-01 시행'));
      AppLocale.set(const Locale('en'), rebuild: false);
      for (final id in koNames.keys) {
        expect(RegExp('[가-힣]').hasMatch(inboxSources.firstWhere((s) => s.id == id).label), isFalse, reason: id);
      }
      final qe = (await inboxSources.firstWhere((x) => x.id == 'qar-assignment').fetch(api, 'me', ['QA'])).single;
      expect(qe.title, 'RT_PRC report Final approval (round 2 · Rev.3)');
      expect(qe.detail, 'Due 2026-12-05 09:00:00');
    });
  });

  group('결함 G(Android 점검) — 미수 금액 단위 · 기준일 기본값', () {
    final ko = lookupAppLocalizations(const Locale('ko'));
    final en = lookupAppLocalizations(const Locale('en'));
    final vi = lookupAppLocalizations(const Locale('vi'));

    test('ko 는 억 원 그대로 · en/vi 는 백만 단위(언어별 구분자) · 0 은 통화 금액', () {
      expect(fmtEok(ko, 450000000), '4.5억 원');
      expect(fmtEok(ko, 0), '0.0억 원');
      expect(fmtEok(en, 450000000), 'KRW 450M');
      expect(fmtEok(vi, 450000000), '450 triệu KRW');
      expect(fmtEok(en, 1234567890), 'KRW 1,234.6M');
      expect(fmtEok(vi, 1234567890), '1.234,6 triệu KRW');
      expect(fmtEok(en, 0), 'KRW 0');
      expect(fmtEok(vi, 0), '0 KRW');
      expect(fmtEok(en, 260000), 'KRW 0.3M');
      for (final v in [0, 260000, 450000000, 1234567890]) {
        expect(fmtEok(en, v), isNot(contains('×')));
        expect(fmtEok(en, v), isNot(contains('100M')));
      }
    });

    test('기준일 기본값: 미수 = 오늘 · 독촉 = 지난달 말일(묶음 AG 사용자 결정)', () {
      expect(todayYmd(DateTime(2026, 12, 4, 23, 59)), '2026-12-04');
      expect(todayYmd(DateTime(2026, 1, 1)), '2026-01-01');
      expect(lastDayOfPrevMonth(DateTime(2026, 12, 4)), '2026-11-30');
      expect(lastDayOfPrevMonth(DateTime(2026, 1, 1)), '2025-12-31');
    });

    testWidgets('기준일 없이 열면 미수 화면 = 오늘, 독촉 화면 = 지난달 말일(월 마감 기준)', (t) async {
      final today = todayYmd();
      final monthEnd = lastDayOfPrevMonth();
      await _open(t, 'ko', '/cst/receivables');
      expect(find.text(today), findsWidgets);
      expect(t.takeException(), isNull);
      for (final lang in ['ko', 'en']) {
        await _open(t, lang, '/cst/dunning');
        expect(find.widgetWithText(TextField, monthEnd), findsOneWidget, reason: '$lang 독촉 기준일 칸');
        expect(find.widgetWithText(TextField, today), findsNothing, reason: '$lang 독촉 기준일은 오늘이 아니다');
        expect(t.takeException(), isNull);
      }
      t.view.reset();
    });
  });

  group('차트 범례 줄바꿈(line_chart.dart)', () {
    for (final w in [200.0, 360.0]) {
      testWidgets('vi ${w.toInt()}px: 긴 범례가 넘치지 않는다(hrq 표준사업장 원래 번역)', (t) async {
        final vi = lookupAppLocalizations(const Locale('vi'));
        t.view.physicalSize = Size(w, 600);
        t.view.devicePixelRatio = 1;
        addTearDown(t.view.reset);
        await t.pumpWidget(MaterialApp(
          locale: const Locale('vi'),
          supportedLocales: appSupportedLocales,
          localizationsDelegates: appLocalizationsDelegates,
          home: Scaffold(
            body: Padding(
              padding: const EdgeInsets.all(8),
              child: LineChart(yTitle: vi.hrqSwRatioPct, xLabels: const ['01', '02'], series: [
                Series(vi.hrqSwDisabledRatioPct, const [10, 20], Colors.blue),
                Series(vi.hrqSwSevereSharePct, const [5, 6], Colors.deepOrange),
                Series('${vi.hrqSwDisabledRatioPct} ${vi.hrqSwSevereSharePct} ${vi.hrqSwDisabledRatioPct} ${vi.hrqSwSevereSharePct}', const [1, 2], Colors.green),
              ]),
            ),
          ),
        ));
        await t.pumpAndSettle();
        expect(t.takeException(), isNull);
        expect(find.text(vi.hrqSwDisabledRatioPct), findsOneWidget);
      });
    }
  });

  for (final lang in ['ko', 'en', 'vi']) {
    for (final w in [360.0, 1280.0]) {
      testWidgets('$lang ${w.toInt()}px: AB 대상 화면 ${_routes.length}개 · 탭 전부 — 예외 · 넘침 없음${lang == 'ko' ? '' : ' · 한글 문구 없음'}', (t) async {
        final hangul = RegExp('[가-힣]');
        final left = <String>{};
        void check(String where) {
          expect(t.takeException(), isNull, reason: '$lang $where ${w.toInt()}px');
          if (lang == 'ko') return;
          for (final s in _renderedTexts(t)) {
            if (hangul.hasMatch(s) && !_dataTexts.any(s.contains)) left.add('$where: $s');
          }
        }

        for (final r in _routes) {
          // 화면은 ListView(보이는 곳만 그림)라 높게 열어 아래 절까지 그린다
          await _open(t, lang, r, w: w, h: 3000);
          expect(AppLocale.languageCode, lang);
          check(r);
          final tabs = find.byType(Tab).evaluate().length;
          for (var i = 0; i < tabs; i++) {
            await t.tap(find.byType(Tab).at(i), warnIfMissed: false);
            await _settle(t);
            check('$r 탭 $i');
          }
        }
        // 법인카드 케이스 상세(행을 눌러 연다)
        await _open(t, lang, '/fcd/cases', w: w, h: 3000);
        await t.tap(find.text('FCD-2026-0001').first, warnIfMissed: false);
        await _settle(t);
        check('/fcd/cases 상세');
        // 회계기간 대사 상세(행을 눌러 연다)
        await _open(t, lang, '/cst/periods', w: w, h: 3000);
        await t.tap(find.text('2026-11').first, warnIfMissed: false);
        await _settle(t);
        check('/cst/periods 대사 상세');
        t.view.reset();
        expect(left, isEmpty, reason: '$lang 화면에 남은 한글 문구');
      });
    }
  }

  /// 입력 대화상자(formDialog) 360 px — en · vi 의 긴 제목 · 안내문 · 칸 이름이 넘치지 않는다
  for (final lang in ['en', 'vi']) {
    testWidgets('$lang 360px: 입력 대화상자(환율 · 평가 · 외화 원가 · 계약 통화 · 검토 큐 · 룰셋 · AI 다시 검토 · 새 보고서 · 최종 등급) 넘침 없음', (t) async {
      final tr = lookupAppLocalizations(Locale(lang));
      Future<void> dialog(String route, Finder button, String title) async {
        await _open(t, lang, route, w: 360, h: 3000);
        expect(button, findsWidgets, reason: '$route 버튼 — $title');
        await t.ensureVisible(button.first);
        await t.pumpAndSettle();
        await t.tap(button.first);
        await t.pumpAndSettle();
        expect(find.byType(AlertDialog), findsOneWidget, reason: '$route $title');
        expect(find.descendant(of: find.byType(AlertDialog), matching: find.text(title)), findsOneWidget, reason: '$route $title');
        expect(t.takeException(), isNull, reason: '$lang $route $title');
        // 대화상자가 화면 폭 안에 있다
        final rect = t.getRect(find.byType(AlertDialog));
        expect(rect.left, greaterThanOrEqualTo(0));
        expect(rect.right, lessThanOrEqualTo(360));
        await t.tap(find.text(tr.commonCancel).last);
        await t.pumpAndSettle();
        expect(find.byType(AlertDialog), findsNothing);
      }

      await dialog('/cst/fx-rates', find.byKey(const ValueKey('fx-register')), tr.cstRateDialog);
      await dialog('/cst/fx-rates', find.byKey(const ValueKey('fx-reval-run')), tr.cstRevalDialog);
      await dialog('/cst/fx-rates', find.byKey(const ValueKey('fx-foreign-cost')), tr.cstCurCostDialog);
      await dialog('/cst/fx-rates', find.widgetWithText(TextButton, tr.cstCurColContractCurrency), tr.cstCurContractDialog('1'));
      await dialog('/cst/periods', find.text(tr.cstPerCloseBtn), tr.cstPerCloseDialog);
      await dialog('/fcd/cases', find.widgetWithText(FilledButton, tr.fcdRunQueue), tr.fcdRunQueue);
      await dialog('/fcd/rulesets', find.byKey(const ValueKey('rs-draft')), tr.fcdDraftDialog);
      await dialog('/qar/rounds/rd1/ai-review', find.byKey(const ValueKey('ai-rerun')), tr.qarRerunDialog);
      await dialog('/reports', find.text(tr.rptNewReport), tr.rptNewReportDialog);
      await dialog('/reports/r1', find.text(tr.rptBtnDecideGrade), tr.rptDecideGradeDialog);
      t.view.reset();
    });
  }

  testWidgets('ko 화면 문구는 예전 그대로 · en/vi 는 번역(보고서 · AI 검토 · 법인카드 · 원가 · 내 할 일)', (t) async {
    await _open(t, 'ko', '/fcd/cases');
    expect(find.text('법인카드 검토 큐'), findsWidgets);
    expect(find.text('감사 표본'), findsOneWidget);
    await _open(t, 'ko', '/cst/periods');
    expect(find.text('마감 조건: HRQ 월 마감 수신 + HRQ↔CST 인·일 대사 MATCHED. 마감한 달에 들어오는 원가는 다음 열린 달로 넘어갑니다.'), findsOneWidget);
    await _open(t, 'ko', '/qar/rounds/rd1/ai-review');
    expect(find.text('AI 검토 결과 — 라운드 1'), findsWidgets);
    expect(find.text('거부 사유: 인용문이 원문에 없음 1 · 근거 데이터 값 불일치 2'), findsOneWidget);
    expect(find.text('보고서 인용 — Opinion · 블록 b1'), findsOneWidget);
    await _open(t, 'ko', '/reports/r1');
    expect(find.text('리비전 Rev.1'), findsOneWidget);
    expect(find.text('QAR 검토 — 라운드 1'), findsOneWidget);
    await _open(t, 'ko', '/inbox');
    expect(find.textContaining(RegExp(r'^내 할 일 \(\d+\)$')), findsOneWidget);
    expect(find.text('EST-1 v2 — 할인 12.0% 승인 — Synthetic opportunity · 한도 10.0%'), findsOneWidget);
    expect(find.text('실행예산 Rev.0 결재 (SUBMITTED) — BAC 15,543,260원 · 예상 이익률 59.03%'), findsOneWidget);

    await _open(t, 'en', '/fcd/cases');
    expect(find.text('Corporate card review queue'), findsWidgets);
    await _open(t, 'en', '/qar/rounds/rd1/ai-review');
    expect(find.text('AI review results — round 1'), findsWidgets);
    await _open(t, 'en', '/inbox');
    expect(find.textContaining(RegExp(r'^My tasks \(\d+\)$')), findsOneWidget);
    expect(find.text('Execution budget Rev.0 approval (SUBMITTED) — BAC KRW 15,543,260 · expected margin 59.03%'), findsOneWidget);
    final vi = lookupAppLocalizations(const Locale('vi'));
    await _open(t, 'vi', '/cst/fx-rates', h: 3000);
    expect(find.text(vi.cstRateTitle), findsWidgets);
    expect(find.text(vi.cstRevalPeriodClose), findsOneWidget);
    t.view.reset();
  });
}
