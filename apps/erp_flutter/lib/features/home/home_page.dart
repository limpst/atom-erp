import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import '../../api/labels.dart';
import '../../auth/auth_state.dart';
import '../../widgets/common.dart';

const _screens = [
  ('/projects', '프로젝트 목록 · 상세', '투입 인원 · 실행예산 · EVM · 수익성 (CORE · CST)'),
  ('/sal/estimates', '견적 작성 · 발행 · 할인 승인', '대가 산정 → 견적 버전 → 발행 · 임원 할인 승인 (SAL)'),
  ('/hrq/timesheets', '타임시트', '주간 입력 · 제출 → PM 승인 → 정정(리비전) (HRQ)'),
  ('/fcd/cases', '법인카드 검토 큐', '케이스 → 소명 요청 · 소명 → 감사 판정 (FCD)'),
  ('/reports', '보고서 · QAR', '리비전 → QAR 검토 상태 → 발행 (RPT · QAR)'),
  ('/fld/field', '현장조사 기록 (오프라인)', '도면 위 결함 핀 · 균열폭/길이 → 로컬 큐 → 온라인 때 동기화 (FLD)'),
];

class HomePage extends StatelessWidget {
  const HomePage({super.key});
  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthState>();
    final s = auth.session;
    return PageScaffold(title: '대시보드', children: [
      Section(
        title: '현재 사용자',
        child: Wrap(spacing: 12, crossAxisAlignment: WrapCrossAlignment.center, children: [
          Text(s?.name ?? '—', style: const TextStyle(fontWeight: FontWeight.bold)),
          Text(s?.roles.map((r) => '$r ${lbl(authRoleLabels, r)}').join(' · ') ?? ''),
          StatusBadge(auth.mode == AuthMode.dev ? 'dev header auth' : 'OIDC', tone: Tone.info),
        ]),
      ),
      Wrap(spacing: 12, runSpacing: 12, children: [
        for (final (path, title, desc) in _screens)
          SizedBox(
            width: 320,
            child: Card(
              child: ListTile(
                title: Text(title, style: TextStyle(color: Theme.of(context).colorScheme.primary)),
                subtitle: Text(desc),
                onTap: () => context.go(path),
              ),
            ),
          ),
      ]),
      const SizedBox(height: 16),
      const Text('모든 데이터는 합성(가짜) 데이터입니다.'),
    ]);
  }
}
