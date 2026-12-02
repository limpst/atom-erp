import 'package:material_ui/material_ui.dart';

import '../../api/i18n_fx_api.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';

/// 보고서 언어(서버 ReportGlossaries.LANGUAGES) — ru 는 용어집 틀만(빈 값은 영어로 대체)
const rptLocaleLabel = {'ko': '한국어', 'en': 'English', 'vi': 'Tiếng Việt', 'ru': 'Русский (틀만)'};

/// 보고서 언어를 바꿀 수 있는 리비전 상태(서버 I18nService 와 같은 규칙)
const rptLanguageEditable = {'DRAFT', 'SNAPSHOT_FROZEN', 'COMPOSING'};

/// 검수 상태 → 표시 · 색
String glossaryStatusLabel(Object? s) => switch ('$s') {
      'SOURCE' => '기준 언어',
      'REVIEWED' => '검수 완료',
      'NEEDS_REVIEW' => '검수 필요',
      'SKELETON' => '틀만(영어로 대체)',
      _ => '$s',
    };

Tone glossaryStatusTone(Object? s) => switch ('$s') {
      'SOURCE' || 'REVIEWED' => Tone.ok,
      'NEEDS_REVIEW' => Tone.warn,
      _ => Tone.danger,
    };

/// 리비전 화면의 "보고서 언어 · 미리보기" 절 (해외 · 다국어 지원, 2026-12-03).
/// - 언어 선택: 용어집 목록(/rpt/glossaries)에서 고른다. 상태가 DRAFT · SNAPSHOT_FROZEN · COMPOSING 일 때만 지정(If-Match).
/// - 미리보기: 고른 언어 템플릿으로 HWPX 를 바인딩한 글자(/rpt/revisions/{id}/preview). 저장하지 않는다.
class ReportLanguagePanel extends StatefulWidget {
  const ReportLanguagePanel({super.key, required this.rev, required this.onChanged});
  final Json rev;
  final VoidCallback onChanged;
  @override
  State<ReportLanguagePanel> createState() => _ReportLanguagePanelState();
}

class _ReportLanguagePanelState extends State<ReportLanguagePanel> {
  String? _sel;
  Future<Json>? _preview;

  String get _revId => '${widget.rev['id']}';
  String get _current => '${widget.rev['language'] ?? 'ko'}';

  @override
  Widget build(BuildContext context) {
    final api = RptI18nApi(context.api.client);
    final status = '${widget.rev['status']}';
    final canEdit = rptLanguageEditable.contains(status) && context.hasRole(['PM', 'ENG', 'ADMIN']);
    return Loader<List<Json>>(
      load: api.glossaries,
      builder: (context, gs, _) {
        final sel = _sel ?? _current;
        final g = gs.where((x) => x['language'] == sel).firstOrNull ?? const <String, dynamic>{};
        return Section(
          title: '보고서 언어 · 미리보기',
          actions: [
            StatusBadge('현재 ${_current.toUpperCase()}', tone: Tone.info),
            if (g.isNotEmpty) StatusBadge('용어집 ${g['glossaryVersion']} · ${glossaryStatusLabel(g['reviewStatus'])}', tone: glossaryStatusTone(g['reviewStatus'])),
          ],
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Wrap(spacing: 8, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
              SizedBox(
                width: 260,
                child: DropdownButtonFormField<String>(
                  key: const ValueKey('rpt-language'),
                  initialValue: gs.any((x) => x['language'] == sel) ? sel : null,
                  isExpanded: true,
                  decoration: const InputDecoration(labelText: '언어', isDense: true),
                  items: [
                    for (final x in gs)
                      DropdownMenuItem(value: '${x['language']}', child: Text('${x['language']} · ${x['name']} (빈 키 ${x['missingKeys']})', overflow: TextOverflow.ellipsis)),
                  ],
                  onChanged: (v) => setState(() {
                    _sel = v;
                    _preview = null;
                  }),
                ),
              ),
              OutlinedButton(
                key: const ValueKey('rpt-preview'),
                onPressed: widget.rev['snapshotId'] == null ? null : () {
                        final f = api.preview(_revId, language: sel);
                        setState(() {
                          _preview = f;
                        });
                      },
                child: const Text('미리보기'),
              ),
              Tooltip(
                message: canEdit ? '' : '초안 · 동결 · 작성 중(COMPOSING) 상태에서 PM · ENG · ADMIN 만',
                child: FilledButton(
                  key: const ValueKey('rpt-set-language'),
                  onPressed: !canEdit || sel == _current
                      ? null
                      : () => act(context, () => api.setLanguage(_revId, sel),
                          ok: (r) => '언어 ${r['language']} 지정${r['recomposed'] == true ? ' · 다시 compose' : ''} — 다시 렌더하세요',
                          then: widget.onChanged),
                  child: const Text('이 언어로 지정'),
                ),
              ),
            ]),
            if (widget.rev['snapshotId'] == null) const Banner2('스냅샷을 동결한 뒤에 미리보기를 볼 수 있습니다.'),
            if (_preview != null)
              FutureBuilder<Json>(
                future: _preview,
                builder: (context, s) {
                  if (s.hasError) return Banner2('미리보기 실패: ${s.error}', tone: Tone.danger);
                  if (!s.hasData) return const Padding(padding: EdgeInsets.all(8), child: LinearProgressIndicator());
                  return PreviewView(data: s.data!);
                },
              ),
          ]),
        );
      },
    );
  }
}

/// 미리보기 결과(서버 preview 응답) — 경고 · 템플릿 · HWPX 검증 · 글자
class PreviewView extends StatelessWidget {
  const PreviewView({super.key, required this.data});
  final Json data;
  @override
  Widget build(BuildContext context) {
    final g = asJson(data['glossary']);
    final h = asJson(data['hwpx']);
    final t = asJson(data['template']);
    final lines = (data['lines'] as List? ?? const []).map((e) => '$e').toList();
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      const SizedBox(height: 8),
      KvList({
        '언어': '${data['language']} (리비전 ${data['revisionLanguage']})',
        '출처': data['source'] == 'STORED' ? '저장된 본문' : '그 언어로 compose 한 미리보기(저장 안 함)',
        '템플릿': '${t['packageRef']} · ${t['semver']}',
        '용어집': '${g['name']} ${g['glossaryVersion']} · ${glossaryStatusLabel(g['reviewStatus'])}${g['fallback'] == null ? '' : ' · 대체 ${g['fallback']}'}',
        'HWPX 검증': h['valid'] == true ? '통과 (문단 ${h['paragraphs']} · 표 ${h['tables']})' : '실패 ${h['errors']}',
      }),
      for (final w in (data['warnings'] as List? ?? const [])) Banner2('$w', tone: Tone.warn),
      Container(
        key: const ValueKey('rpt-preview-lines'),
        constraints: const BoxConstraints(maxHeight: 360),
        padding: const EdgeInsets.all(8),
        decoration: BoxDecoration(border: Border.all(color: Theme.of(context).colorScheme.outlineVariant)),
        child: ListView(shrinkWrap: true, children: [for (final l in lines) Padding(padding: const EdgeInsets.symmetric(vertical: 2), child: SelectableText(l))]),
      ),
    ]);
  }
}

/// /rpt/glossary — 보고서 용어집(다국어) 검수 화면: 언어별 검수 상태 + 키 × 언어 비교 표
class ReportGlossaryPage extends StatelessWidget {
  const ReportGlossaryPage({super.key});
  @override
  Widget build(BuildContext context) {
    final api = RptI18nApi(context.api.client);
    return PageScaffold(title: '보고서 용어집 (다국어)', children: [
      const Banner2('기술 용어 번역은 이 용어집 파일로만 바꾼다(기계 번역 API 없음). 검수 필요 언어는 책임기술자 확인 뒤 REVIEWED 로 올린다.'),
      Loader<List<Json>>(
        load: () async {
          final list = await api.glossaries();
          return [for (final g in list) await api.glossary('${g['language']}')];
        },
        builder: (context, gs, _) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          Section(
            title: '언어',
            child: DataTableView<Json>(rows: gs, searchable: false, columns: [
              jc('언어', 'language'),
              jc('이름', 'name'),
              jc('판', 'glossaryVersion'),
              Col('검수', (g) => asJson(g['review'])['status'],
                  cell: (g) => StatusBadge(glossaryStatusLabel(asJson(g['review'])['status']), tone: glossaryStatusTone(asJson(g['review'])['status']))),
              jc('대체 언어', 'fallback'),
              Col('빈 키', (g) => (g['missingKeys'] as List? ?? const []).length, numeric: true),
            ]),
          ),
          Section(title: '용어 비교 (섹션 · 보고서 유형 · 결함 · 부재 · 등급)', child: GlossaryTable(glossaries: gs)),
        ]),
      ),
    ]);
  }
}

/// 용어집 비교 표(언어 × 키) — 검수자가 한 화면에서 본다
class GlossaryTable extends StatelessWidget {
  const GlossaryTable({super.key, required this.glossaries});
  final List<Json> glossaries;
  @override
  Widget build(BuildContext context) {
    final rows = <Json>[];
    final ko = glossaries.where((g) => g['language'] == 'ko').firstOrNull;
    if (ko == null) return const Text('용어집 없음');
    for (final group in const ['sections', 'reportTypes', 'defectTypes', 'memberTypes', 'grades']) {
      for (final k in asJson(ko[group]).keys) {
        rows.add({'key': '$group.$k', for (final g in glossaries) '${g['language']}': asJson(g[group])[k]});
      }
    }
    return DataTableView<Json>(rows: rows, columns: [
      jc('키', 'key'),
      for (final g in glossaries) jc('${g['language']}', '${g['language']}'),
    ]);
  }
}
