/// 사이드 메뉴 — erp-web src/app/nav.ts 와 같은 항목 · 역할(ATOM-LIB-001 §3 도메인 그룹 G1~G6 + 공통).
/// Flutter 에만 있는 항목: G1 "현장조사 기록 (오프라인)" — 태블릿 · Android 현장 앱 화면.
class NavItem {
  const NavItem(this.label, this.module, {this.path, this.roles});
  final String label, module;

  /// 없으면 준비 중(비활성)
  final String? path;

  /// 없으면 모두에게 표시
  final List<String>? roles;
}

class NavGroup {
  const NavGroup(this.id, this.label, this.items);
  final String id, label;
  final List<NavItem> items;
}

const List<NavGroup> nav = [
  NavGroup('COMMON', '공통', [
    NavItem('대시보드', 'HOME', path: '/'),
    NavItem('내 할 일', 'ALL', path: '/inbox'),
    NavItem('프로젝트', 'CORE·CST', path: '/projects'),
    NavItem('관리 › 영업팀장 그룹', 'SAL', path: '/admin/sales-group', roles: ['ADMIN']),
    NavItem('관리 › QA 검토자', 'QAR', path: '/admin/qa-reviewers', roles: ['ADMIN']),
    NavItem('관리 › 표준 노임 단가', 'CST', path: '/admin/labor-rates', roles: ['ADMIN', 'EXEC', 'FIN', 'SYSADMIN']),
  ]),
  NavGroup('G1', 'G1 현장·비전 AI', [
    NavItem('현장조사 (관리)', 'FLD', path: '/fld', roles: ['PM', 'ENG', 'QA', 'EXEC', 'AUDITOR', 'ADMIN']),
    NavItem('현장조사 기록 (오프라인)', 'FLD', path: '/fld/field', roles: ['PM', 'ENG', 'QA', 'ADMIN']),
    NavItem('조사 회차 · 구역 설정', 'FLD', path: '/fld/setup', roles: ['PM', 'ADMIN']),
    NavItem('AI Job · 모델 · 제안', 'AIP', path: '/aip', roles: ['EXEC', 'PM', 'ENG', 'QA', 'SYSADMIN', 'AUDITOR']),
    NavItem('AI 균열 검토', 'AIP', path: '/aip/crack-review', roles: ['PM', 'ENG']),
    NavItem('결함 진행 추적', 'FLD', path: '/defect-trend', roles: ['PM', 'ENG', 'QA', 'EXEC', 'AUDITOR']),
    NavItem('균열 라벨링 작업', 'AIP', path: '/aip/labeling', roles: ['LABELER']),
    NavItem('라벨 검수 · 할당', 'AIP', path: '/aip/label-review', roles: ['QA', 'SYSADMIN']),
    NavItem('드론 점검 · 비행계획', 'EQP·AIP', path: '/drone', roles: ['PM', 'ENG', 'QA', 'EXEC', 'ADMIN']),
  ]),
  NavGroup('G2', 'G2 진단 보고·표준', [
    NavItem('시설물', 'FAC', path: '/fac/buildings'),
    NavItem('점검 도래', 'FAC', path: '/fac/dues', roles: ['EXEC', 'SALES', 'PM']),
    NavItem('보고서 · QAR 검토', 'RPT·QAR', path: '/reports'),
    NavItem('AI 검토 결과 (QA)', 'QAR', path: '/qar/ai-review', roles: ['QA', 'SYSADMIN']),
    NavItem('보고서 용어집 (다국어)', 'RPT', path: '/rpt/glossary', roles: ['EXEC', 'PM', 'ENG', 'QA', 'ADMIN', 'SYSADMIN', 'AUDITOR']),
  ]),
  NavGroup('G3', 'G3 재무·회계·감사', [
    NavItem('법인카드 검토 큐', 'FCD', path: '/fcd/cases'),
    NavItem('법인카드 가져오기 · 중복', 'FCD', path: '/fcd/imports', roles: ['FIN', 'ADMIN', 'AUDITOR']),
    NavItem('탐지 룰셋 (4-eyes)', 'FCD', path: '/fcd/rulesets', roles: ['FIN', 'AUDITOR', 'EXEC']),
    NavItem('법인카드 목록', 'FCD', path: '/fcd/cards', roles: ['FIN', 'ADMIN', 'EXEC', 'AUDITOR']),
    NavItem('원가 회계기간 · 대사', 'CST', path: '/cst/periods', roles: ['EXEC', 'ADMIN', 'FIN', 'AUDITOR', 'SYSADMIN']),
    NavItem('원가 원장 · EVM', 'CST', path: '/cst/ledger', roles: ['EXEC', 'PM', 'ADMIN', 'FIN', 'AUDITOR']),
    NavItem('다통화 원가 · 환율', 'CST', path: '/cst/fx-rates', roles: ['EXEC', 'PM', 'ADMIN', 'FIN', 'AUDITOR', 'SYSADMIN']),
    NavItem('미수 현황 · 통장 대사', 'CST', path: '/cst/receivables', roles: ['EXEC', 'ADMIN', 'FIN', 'AUDITOR']),
    NavItem('독촉 통지 (4-eyes)', 'CST', path: '/cst/dunning', roles: ['EXEC', 'ADMIN', 'FIN', 'AUDITOR']),
    NavItem('환산손익 계정 매핑 (더존)', 'CST', path: '/cst/fx-account-mappings', roles: ['EXEC', 'ADMIN', 'FIN', 'AUDITOR']),
  ]),
  NavGroup('G4', 'G4 영업·견적·고객', [
    NavItem('영업 파이프라인 · 공고', 'SAL', path: '/sal/pipeline', roles: ['SALES', 'EXEC', 'ADMIN']),
    NavItem('영업기회 · 견적', 'SAL', path: '/sal/estimates'),
    NavItem('점검 도래 자동 영업', 'SAL', path: '/sal/due-leads', roles: ['SALES', 'EXEC', 'ADMIN', 'AUDITOR', 'SYSADMIN']),
    NavItem('고객 포털(고객 전용 /portal)', 'PTL'),
  ]),
  NavGroup('G5', 'G5 인력·자원', [
    NavItem('타임시트', 'HRQ', path: '/hrq/timesheets'),
    NavItem('인력 · 자격', 'HRQ', path: '/hrq/people', roles: ['EXEC', 'PM', 'QA', 'ADMIN', 'SYSADMIN', 'AUDITOR', 'ENG']),
    NavItem('등록요건 · 예측', 'HRQ', path: '/hrq/compliance', roles: ['EXEC', 'SALES', 'PM', 'QA', 'ADMIN', 'SYSADMIN']),
    NavItem('HRQ 월 마감', 'HRQ', path: '/hrq/month-close', roles: ['EXEC', 'PM', 'ADMIN', 'SYSADMIN']),
    NavItem('표준사업장 고용 지표', 'HRQ', path: '/hrq/standard-workplace', roles: ['EXEC', 'ADMIN', 'AUDITOR']),
    NavItem('장비 · 교정', 'EQP', path: '/eqp/equipment'),
    NavItem('장비 예약 · 반출', 'EQP', path: '/eqp/reservations', roles: ['PM', 'ENG', 'ADMIN', 'EXEC']),
  ]),
  NavGroup('G6', 'G6 감리·해체', [
    NavItem('해체 · 감리', 'DEM', path: '/dem', roles: ['EXEC', 'SALES', 'PM', 'ENG', 'QA', 'ADMIN']),
    NavItem('감리일지 작성 · 정정', 'DEM', path: '/dem/logs', roles: ['PM', 'ENG', 'EXEC', 'QA', 'ADMIN']),
  ]),
];

/// 역할로 보이는 메뉴만
List<NavGroup> navFor(bool Function(List<String>) hasRole) => [
      for (final g in nav) NavGroup(g.id, g.label, [for (final i in g.items) if (i.roles == null || hasRole(i.roles!)) i]),
    ];
