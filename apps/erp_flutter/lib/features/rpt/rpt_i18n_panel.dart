import 'package:material_ui/material_ui.dart';

import '../../api/i18n_fx_api.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';

/// 보고서 언어(서버 ReportGlossaries.LANGUAGES) — ru 는 용어집 틀만(빈 값은 영어로 대체).
/// 키 순서 · ko 값은 예전 const 표와 같다. en · vi 이름은 그 언어 자체 이름이라 번역하지 않는다(묶음 AB 에서 getter 로).
Map<String, String> get rptLocaleLabel {
  final t = AppLocale.strings;
  return {'ko': t.rptLangKo, 'en': 'English', 'vi': 'Tiếng Việt', 'ru': t.rptLangRu};
}

/// 보고서 언어를 바꿀 수 있는 리비전 상태(서버 I18nService 와 같은 규칙)
const rptLanguageEditable = {'DRAFT', 'SNAPSHOT_FROZEN', 'COMPOSING'};

/// 검수 상태 → 표시(현재 화면 언어) · 색
String glossaryStatusLabel(Object? s) => switch ('$s') {
      'SOURCE' => AppLocale.strings.rptGlsSource,
      'REVIEWED' => AppLocale.strings.rptGlsReviewed,
      'NEEDS_REVIEW' => AppLocale.strings.rptGlsNeedsReview,
      'SKELETON' => AppLocale.strings.rptGlsSkeleton,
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
    final t = context.l10n;
    final status = '${widget.rev['status']}';
    final canEdit = rptLanguageEditable.contains(status) && context.hasRole(['PM', 'ENG', 'ADMIN']);
    return Loader<List<Json>>(
      load: api.glossaries,
      builder: (context, gs, _) {
        final sel = _sel ?? _current;
        final g = gs.where((x) => x['language'] == sel).firstOrNull ?? const <String, dynamic>{};
        return Section(
          title: t.rptLangPanelTitle,
          actions: [
            StatusBadge(t.rptLangCurrent(_current.toUpperCase()), tone: Tone.info),
            if (g.isNotEmpty) StatusBadge(t.rptGlossaryBadge('${g['glossaryVersion']}', glossaryStatusLabel(g['reviewStatus'])), tone: glossaryStatusTone(g['reviewStatus'])),
          ],
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Wrap(spacing: 8, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
              SizedBox(
                width: 260,
                child: DropdownButtonFormField<String>(
                  key: const ValueKey('rpt-language'),
                  initialValue: gs.any((x) => x['language'] == sel) ? sel : null,
                  isExpanded: true,
                  decoration: InputDecoration(labelText: t.rptLanguage, isDense: true),
                  items: [
                    for (final x in gs)
                      DropdownMenuItem(value: '${x['language']}', child: Text(t.rptGlossaryOption('${x['language']}', '${x['name']}', '${x['missingKeys']}'), overflow: TextOverflow.ellipsis)),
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
                child: Text(t.rptPreview),
              ),
              Tooltip(
                message: canEdit ? '' : t.rptLangEditTip,
                child: FilledButton(
                  key: const ValueKey('rpt-set-language'),
                  onPressed: !canEdit || sel == _current
                      ? null
                      : () => act(context, () => api.setLanguage(_revId, sel),
                          ok: (r) => r['recomposed'] == true ? t.rptLangSetRecomposed('${r['language']}') : t.rptLangSet('${r['language']}'),
                          then: widget.onChanged),
                  child: Text(t.rptSetLanguage),
                ),
              ),
            ]),
            if (widget.rev['snapshotId'] == null) Banner2(t.rptPreviewNeedsSnapshot),
            if (_preview != null)
              FutureBuilder<Json>(
                future: _preview,
                builder: (context, s) {
                  if (s.hasError) return Banner2(t.rptPreviewFailed('${s.error}'), tone: Tone.danger);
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
    final tp = asJson(data['template']);
    final t = context.l10n;
    final lines = (data['lines'] as List? ?? const []).map((e) => '$e').toList();
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      const SizedBox(height: 8),
      KvList({
        t.rptLanguage: t.rptPreviewLang('${data['language']}', '${data['revisionLanguage']}'),
        t.rptSource: data['source'] == 'STORED' ? t.rptSourceStored : t.rptSourceComposed,
        t.rptTemplate: '${tp['packageRef']} · ${tp['semver']}',
        t.rptGlossary: '${g['name']} ${g['glossaryVersion']} · ${glossaryStatusLabel(g['reviewStatus'])}${g['fallback'] == null ? '' : ' · ${t.rptGlossaryFallback('${g['fallback']}')}'}',
        t.rptHwpxCheck: h['valid'] == true ? t.rptHwpxPass('${h['paragraphs']}', '${h['tables']}') : t.rptHwpxFail('${h['errors']}'),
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
    final t = context.l10n;
    return PageScaffold(title: t.rptGlossaryPageTitle, children: [
      Banner2(t.rptGlossaryBanner),
      Loader<List<Json>>(
        load: () async {
          final list = await api.glossaries();
          return [for (final g in list) await api.glossary('${g['language']}')];
        },
        builder: (context, gs, _) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          Section(
            title: t.rptLanguage,
            child: DataTableView<Json>(rows: gs, searchable: false, columns: [
              jc(t.rptLanguage, 'language'),
              jc(t.rptColName, 'name'),
              jc(t.rptColVersion, 'glossaryVersion'),
              Col(t.rptColReview, (g) => asJson(g['review'])['status'],
                  cell: (g) => StatusBadge(glossaryStatusLabel(asJson(g['review'])['status']), tone: glossaryStatusTone(asJson(g['review'])['status']))),
              jc(t.rptColFallback, 'fallback'),
              Col(t.rptColMissingKeys, (g) => (g['missingKeys'] as List? ?? const []).length, numeric: true),
            ]),
          ),
          Section(title: t.rptGlossaryCompare, child: GlossaryTable(glossaries: gs)),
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
    final t = context.l10n;
    if (ko == null) return Text(t.rptNoGlossary);
    for (final group in const ['sections', 'reportTypes', 'defectTypes', 'memberTypes', 'grades']) {
      for (final k in asJson(ko[group]).keys) {
        rows.add({'key': '$group.$k', for (final g in glossaries) '${g['language']}': asJson(g[group])[k]});
      }
    }
    return DataTableView<Json>(rows: rows, columns: [
      jc(t.rptColKey, 'key'),
      for (final g in glossaries) jc('${g['language']}', '${g['language']}'),
    ]);
  }
}
