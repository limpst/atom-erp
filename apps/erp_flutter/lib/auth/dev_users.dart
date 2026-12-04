/// 개발 모드(local-noauth) 합성 사용자 — erp-web src/auth/devUsers.ts 와 같은 ID.
/// dev 서버 시드(DevServer · DevSeed)가 core.employee 에 같은 값으로 넣는다. 실존 인물 아님(합성 데이터).
class DevUser {
  const DevUser(this.id, this.name, this.roles, {this.note, this.clientName});
  final String id, name;
  final List<String> roles;
  final String? note;

  /// CUSTOMER(고객 포털) 사용자의 고객사 이름 — 선택 시 고객 목록에서 ID 를 찾아 X-Client-Org-Id 로 보낸다
  final String? clientName;
}

String devUserId(int n) => '00000000-0000-7000-8000-${n.toRadixString(16).padLeft(12, '0')}';

final List<DevUser> devUsers = [
  DevUser(devUserId(1), '김임원', ['EXEC'], note: '할인 승인 · 계약 결재 · 예산 승인'),
  DevUser(devUserId(2), '박영업', ['SALES'], note: '견적 작성 · 발행(할인 5%)'),
  DevUser(devUserId(3), '이영업팀장', ['SALES'], note: '영업팀장(할인 10%) — 공통 › 관리 › 영업팀장 그룹'),
  DevUser(devUserId(4), '최책임', ['PM'], note: '프로젝트 책임 · 타임시트 승인'),
  DevUser(devUserId(5), '정참여', ['ENG', 'EMPLOYEE'], note: '타임시트 입력 · 카드 소명'),
  DevUser(devUserId(6), '한품질', ['QA'], note: 'QAR 검토'),
  DevUser(devUserId(7), '오감사', ['AUDITOR'], note: '법인카드 판정'),
  DevUser(devUserId(8), '윤재무', ['FIN'], note: '카드 명세서 · 검토 큐 · 정산'),
  DevUser(devUserId(9), '서경영', ['ADMIN'], note: '경영지원(전체 조회)'),
  DevUser(devUserId(10), '문책임2', ['PM'], note: '최종 승인자(직무 분리용 두 번째 PM)'),
  DevUser(devUserId(13), '시스템관리', ['SYSADMIN'], note: '원가 회계 재오픈 · AI 모델 단계 전이(운영)'),
  DevUser(devUserId(14), '겸직임원', ['SALES', 'EXEC'], note: '영업+임원 겸직 — 본인 견적 할인 승인 불가(SAL-06)'),
  DevUser(devUserId(15), '겸직책임', ['PM', 'ENG', 'EXEC'], note: 'PM·ENG·임원 겸직 — 본인 타임시트 · 본인이 올린 예산 승인 불가'),
  DevUser(devUserId(16), '강라벨', ['LABELER'], note: '균열 라벨링 직무(장애인 표준사업장 × AI) — 과제 받기 · 제출'),
  DevUser(devUserId(11), '(고객A) 한빛 담당', ['CUSTOMER'], clientName: '(합성) 한빛자산관리', note: '고객 포털 — 한빛자산관리'),
  DevUser(devUserId(12), '(고객B) 푸른 담당', ['CUSTOMER'], clientName: '(합성) 푸른시설공단', note: '고객 포털 — 푸른시설공단'),
];
