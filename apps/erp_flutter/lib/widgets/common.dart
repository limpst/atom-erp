import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import '../api/erp_api.dart';
import '../api/http_client.dart';
import '../auth/auth_state.dart';
import '../l10n/formats.dart';
import '../l10n/l10n.dart';

export '../api/http_client.dart' show Json, asList, asJson, ProblemError;

// ------------------------------------------------------------------ 형식

// 언어별 형식(ko 는 예전과 문자 단위로 같음) — 본체는 lib/l10n/formats.dart, 언어는 현재 화면 언어. docs/I18N.md "숫자 · 날짜 형식"

/// 정수로 반올림한 금액 · 수, 통화 표시 없음: ko · en 1,234,567 · vi 1.234.567
String fmtMoney(Object? v) => formatAmount(v);

/// 원화 금액(통화 표시 포함): ko 1,234,567원 · en KRW 1,234,567 · vi 1.234.567 ₩
String fmtKrw(Object? v) => formatKrw(v);

/// 수: 정수면 [fmtMoney], 아니면 소수 [digits] 자리(ko · en 12.35 · vi 12,35)
String fmtNum(Object? v, [int digits = 2]) => formatDecimal(v, digits: digits);

/// 날짜 · 시각(기기 시간대): ko 2026-12-03 14:05 · en Dec 3, 2026 14:05 · vi 03/12/2026 14:05
String fmtDateTime(Object? v) => formatDateTime(v);

/// 날짜: ko 2026-12-03 · en Dec 3, 2026 · vi 03/12/2026
String fmtDate(Object? v) => formatDate(v);

String short(Object? id, [int n = 8]) => id == null ? '—' : ('$id'.length > n ? '${'$id'.substring(0, n)}…' : '$id');
String todayIso() => DateTime.now().toIso8601String().substring(0, 10);
String thisMonth() => todayIso().substring(0, 7).replaceAll('-', '');

// ------------------------------------------------------------------ 접근자

extension Ctx on BuildContext {
  ErpApi get api => read<ErpApi>();
  AuthState get auth => read<AuthState>();
  bool hasRole(List<String> roles) => read<AuthState>().hasRole(roles);
  String get me => read<AuthState>().session?.actorId ?? '';
  void go(String path) => Navigator.of(this).pushNamed(path);
}

// ------------------------------------------------------------------ 표시 부품

enum Tone { ok, warn, danger, info, none }

/// 상태 색. 밝은 · 어두운 테마 각각 배지 배경(12 % 같은 색) 위 글자 대비 4.5:1 이상(WCAG 1.4.3, 시험 a11y_wcag_test).
Color toneColor(BuildContext c, Tone t) => toneColorOf(Theme.of(c).colorScheme, t);

Color toneColorOf(ColorScheme s, Tone t) {
  final dark = s.brightness == Brightness.dark;
  switch (t) {
    case Tone.ok:
      return dark ? const Color(0xFF81C784) : const Color(0xFF1B5E20);
    case Tone.warn:
      return dark ? const Color(0xFFFFB74D) : const Color(0xFF8A4B00);
    case Tone.danger:
      return s.error;
    case Tone.info:
      return s.primary;
    case Tone.none:
      return s.onSurfaceVariant; // outline 은 그래픽용(3:1)이라 글자에는 모자람
  }
}

class StatusBadge extends StatelessWidget {
  const StatusBadge(this.text, {super.key, this.tone = Tone.none});
  final String text;
  final Tone tone;
  @override
  Widget build(BuildContext context) {
    final c = toneColor(context, tone);
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
      decoration: BoxDecoration(color: c.withValues(alpha: 0.12), borderRadius: BorderRadius.circular(10), border: Border.all(color: c.withValues(alpha: 0.5))),
      child: Text(text, style: TextStyle(color: c, fontSize: 12, fontWeight: FontWeight.w600)),
    );
  }
}

class Kpi extends StatelessWidget {
  const Kpi(this.label, this.value, {super.key, this.tone = Tone.none});
  final String label, value;
  final Tone tone;
  @override
  Widget build(BuildContext context) => Card(
        child: Container(
          constraints: const BoxConstraints(minWidth: 140),
          padding: const EdgeInsets.all(12),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, mainAxisSize: MainAxisSize.min, children: [
            Text(label, style: Theme.of(context).textTheme.labelMedium),
            const SizedBox(height: 4),
            Text(value,
                style: Theme.of(context).textTheme.titleLarge?.copyWith(color: tone == Tone.none ? null : toneColor(context, tone))),
          ]),
        ),
      );
}

class Section extends StatelessWidget {
  const Section({super.key, required this.title, required this.child, this.actions = const []});
  final String title;
  final Widget child;
  final List<Widget> actions;
  @override
  Widget build(BuildContext context) => Card(
        margin: const EdgeInsets.only(bottom: 16),
        child: Padding(
          padding: const EdgeInsets.all(12),
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Wrap(crossAxisAlignment: WrapCrossAlignment.center, spacing: 8, runSpacing: 4, children: [
              Semantics(header: true, child: Text(title, style: Theme.of(context).textTheme.titleMedium)), // 머리글(1.3.1 · 2.4.6)
              ...actions,
            ]),
            const SizedBox(height: 8),
            child,
          ]),
        ),
      );
}

class PageScaffold extends StatelessWidget {
  const PageScaffold({super.key, required this.title, required this.children, this.actions = const []});
  final String title;
  final List<Widget> children;
  final List<Widget> actions;
  @override
  Widget build(BuildContext context) => ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Wrap(crossAxisAlignment: WrapCrossAlignment.center, spacing: 12, runSpacing: 8, children: [
            Semantics(header: true, child: Text(title, style: Theme.of(context).textTheme.headlineSmall)), // 화면 제목(1.3.1 · 2.4.6)
            ...actions,
          ]),
          const SizedBox(height: 12),
          ...children,
        ],
      );
}

class ProblemBox extends StatelessWidget {
  const ProblemBox(this.error, {super.key, this.onRetry});
  final Object error;
  final VoidCallback? onRetry;
  @override
  Widget build(BuildContext context) {
    final e = error;
    final t = context.l10n;
    // 제목 · 상태 설명은 현재 언어, 본문(detail)은 서버 문구 그대로(lib/l10n/l10n.dart)
    final title = problemTitle(t, e);
    final detail = problemDetail(t, e);
    final hint = e is ProblemError && e.status != 0 ? problemStatusHint(t, e.status) : null;
    return Card(
      color: Theme.of(context).colorScheme.errorContainer,
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(title, style: TextStyle(fontWeight: FontWeight.bold, color: Theme.of(context).colorScheme.onErrorContainer)),
          if (hint != null) Text(hint, key: const ValueKey('problem-status-hint'), style: TextStyle(color: Theme.of(context).colorScheme.onErrorContainer)),
          Text(detail, style: TextStyle(color: Theme.of(context).colorScheme.onErrorContainer)),
          if (e is ProblemError && e.errors.isNotEmpty)
            Text(problemFieldErrors(e).join('\n'), key: const ValueKey('problem-field-errors'), style: const TextStyle(fontSize: 12)),
          if (e is ProblemError && problemTraceId(e) != null)
            SelectableText('traceId ${problemTraceId(e)}', key: const ValueKey('problem-trace-id'), style: const TextStyle(fontSize: 12, fontFamily: 'monospace')),
          if (onRetry != null) TextButton(onPressed: onRetry, child: Text(t.commonRetry)),
        ]),
      ),
    );
  }
}

class Banner2 extends StatelessWidget {
  const Banner2(this.text, {super.key, this.tone = Tone.info});
  final String text;
  final Tone tone;
  @override
  Widget build(BuildContext context) {
    final c = toneColor(context, tone);
    return Container(
      margin: const EdgeInsets.only(bottom: 8),
      padding: const EdgeInsets.all(10),
      decoration: BoxDecoration(color: c.withValues(alpha: 0.10), border: Border(left: BorderSide(color: c, width: 4))),
      child: Text(text),
    );
  }
}

/// 진행 단계 표시(보고서 리비전 · QAR)
class Steps extends StatelessWidget {
  const Steps(this.steps, this.current, {super.key});
  final Map<String, String> steps;
  final String? current;
  @override
  Widget build(BuildContext context) {
    final keys = steps.keys.toList();
    final ci = keys.indexOf(current ?? '');
    return Wrap(spacing: 4, runSpacing: 4, children: [
      for (var i = 0; i < keys.length; i++)
        Chip(
          label: Text(steps[keys[i]]!),
          backgroundColor: i == ci
              ? Theme.of(context).colorScheme.primaryContainer
              : (i < ci ? Theme.of(context).colorScheme.surfaceContainerHighest : null),
          avatar: i < ci ? const Icon(Icons.check, size: 16) : null,
        ),
    ]);
  }
}

/// key: value 줄 묶음
class KvList extends StatelessWidget {
  const KvList(this.items, {super.key});
  final Map<String, Object?> items;
  @override
  Widget build(BuildContext context) => Wrap(spacing: 24, runSpacing: 6, children: [
        for (final e in items.entries)
          Row(mainAxisSize: MainAxisSize.min, children: [
            Flexible(child: Text('${e.key}: ', style: Theme.of(context).textTheme.labelMedium)), // 320px · 글자 200 % 에서 넘침 방지(1.4.10)
            Flexible(child: SelectableText(e.value == null ? '—' : '${e.value}')),
          ]),
      ]);
}

// ------------------------------------------------------------------ 동작 · 대화상자

/// 서버 호출 + 결과 알림(SnackBar). 성공하면 [then] 실행.
Future<T?> act<T>(BuildContext context, Future<T> Function() fn, {String Function(T r)? ok, VoidCallback? then}) async {
  final m = ScaffoldMessenger.maybeOf(context);
  final scheme = Theme.of(context).colorScheme;
  final t = context.l10n;
  try {
    final r = await fn();
    m?.showSnackBar(SnackBar(content: Text(ok == null ? t.commonDone : ok(r))));
    then?.call();
    return r;
  } catch (e) {
    m?.showSnackBar(SnackBar(
      backgroundColor: scheme.error, // 글자 onError — 대비 4.5:1(1.4.3)
      content: Text(problemSnack(t, e), style: TextStyle(color: scheme.onError)),
      duration: const Duration(seconds: 6),
    ));
    return null;
  }
}

enum FKind { text, number, date, multiline, select, check }

class FSpec {
  const FSpec(this.key, this.label, {this.kind = FKind.text, this.options = const {}, this.initial, this.required = false, this.hint});
  final String key, label;
  final FKind kind;
  final Map<String, String> options;
  final Object? initial;
  final bool required;
  final String? hint;
}

/// 간단한 입력 대화상자. 값은 문자열(숫자 칸은 num, 체크는 bool)로 돌려준다. 취소면 null. [submit] 이 없으면 "저장"(현재 언어).
Future<Map<String, dynamic>?> formDialog(BuildContext context, String title, List<FSpec> fields, {String? submit, String? note}) {
  return showDialog<Map<String, dynamic>>(context: context, builder: (_) => _FormDialog(title: title, fields: fields, submit: submit, note: note));
}

class _FormDialog extends StatefulWidget {
  const _FormDialog({required this.title, required this.fields, this.submit, this.note});
  final String title;
  final String? submit, note;
  final List<FSpec> fields;
  @override
  State<_FormDialog> createState() => _FormDialogState();
}

class _FormDialogState extends State<_FormDialog> {
  final _values = <String, dynamic>{};
  final _ctrl = <String, TextEditingController>{};
  String? _err;

  @override
  void initState() {
    super.initState();
    for (final f in widget.fields) {
      if (f.kind == FKind.select) {
        _values[f.key] = f.initial ?? (f.options.isEmpty ? null : f.options.keys.first);
      } else if (f.kind == FKind.check) {
        _values[f.key] = f.initial == true;
      } else {
        _ctrl[f.key] = TextEditingController(text: f.initial == null ? '' : '${f.initial}');
      }
    }
  }

  @override
  void dispose() {
    for (final c in _ctrl.values) {
      c.dispose();
    }
    super.dispose();
  }

  Widget _field(FSpec f) {
    switch (f.kind) {
      case FKind.select:
        return DropdownButtonFormField<String>(
          key: ValueKey('f-${f.key}'),
          initialValue: _values[f.key] as String?,
          isExpanded: true,
          decoration: InputDecoration(labelText: f.label),
          items: [for (final e in f.options.entries) DropdownMenuItem(value: e.key, child: Text(e.value, overflow: TextOverflow.ellipsis))],
          onChanged: (v) => setState(() => _values[f.key] = v),
        );
      case FKind.check:
        return CheckboxListTile(
          key: ValueKey('f-${f.key}'),
          contentPadding: EdgeInsets.zero,
          title: Text(f.label),
          value: _values[f.key] as bool,
          onChanged: (v) => setState(() => _values[f.key] = v ?? false),
        );
      default:
        return TextField(
          key: ValueKey('f-${f.key}'),
          controller: _ctrl[f.key],
          maxLines: f.kind == FKind.multiline ? 8 : 1,
          keyboardType: f.kind == FKind.number ? const TextInputType.numberWithOptions(decimal: true, signed: true) : null,
          decoration: InputDecoration(labelText: f.label + (f.required ? ' *' : ''), hintText: f.hint ?? (f.kind == FKind.date ? 'yyyy-MM-dd' : null)),
        );
    }
  }

  void _submit() {
    final out = <String, dynamic>{};
    for (final f in widget.fields) {
      if (f.kind == FKind.select || f.kind == FKind.check) {
        out[f.key] = _values[f.key];
      } else {
        final t = _ctrl[f.key]!.text.trim();
        if (f.required && t.isEmpty) {
          setState(() => _err = context.l10n.formRequired(f.label));
          return;
        }
        if (f.kind == FKind.number) {
          if (t.isEmpty) {
            out[f.key] = null;
          } else {
            final n = num.tryParse(t.replaceAll(',', ''));
            if (n == null) {
              setState(() => _err = context.l10n.formNumber(f.label));
              return;
            }
            out[f.key] = n;
          }
        } else {
          out[f.key] = t.isEmpty ? null : t;
        }
      }
    }
    Navigator.of(context).pop(out);
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
        title: Text(widget.title),
        content: SizedBox(
          width: 480,
          child: SingleChildScrollView(
            child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              // 아래 칸의 떠 있는 라벨(outlined)이 칸 위로 반쯤 올라오므로 간격을 둔다 — 없으면 안내문과 겹친다(Android 점검 2026-12-04)
              if (widget.note != null)
                Padding(
                  key: const ValueKey('form-note'),
                  padding: const EdgeInsets.only(bottom: 16),
                  child: Text(widget.note!, style: Theme.of(context).textTheme.bodySmall),
                ),
              for (final f in widget.fields) Padding(padding: const EdgeInsets.only(bottom: 8), child: _field(f)),
              // 입력 오류는 글자로 알리고(3.3.1) 화면 낭독기가 바로 읽는다(4.1.3)
              if (_err != null) Semantics(liveRegion: true, child: Text(_err!, style: TextStyle(color: Theme.of(context).colorScheme.error))),
            ]),
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.of(context).pop(), child: Text(context.l10n.commonCancel)),
          FilledButton(key: const ValueKey('form-submit'), onPressed: _submit, child: Text(widget.submit ?? context.l10n.commonSave)),
        ],
      );
}

/// 확인 대화상자. [ok] 가 없으면 "확인"(현재 언어).
Future<bool> confirm(BuildContext context, String message, {String? ok}) async =>
    (await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(content: Text(message), actions: [
        TextButton(onPressed: () => Navigator.pop(c, false), child: Text(c.l10n.commonCancel)),
        FilledButton(onPressed: () => Navigator.pop(c, true), child: Text(ok ?? c.l10n.commonOk)),
      ]),
    )) ??
    false;

/// JSON 내용을 읽기 전용으로 보여 준다(상세 · 이력)
Future<void> showJson(BuildContext context, String title, Object? data) => showDialog(
      context: context,
      builder: (c) => AlertDialog(
        title: Text(title),
        content: SizedBox(width: 640, child: SingleChildScrollView(child: SelectableText(prettyJson(data), style: const TextStyle(fontFamily: 'monospace', fontSize: 12)))),
        actions: [TextButton(onPressed: () => Navigator.pop(c), child: Text(c.l10n.commonClose))],
      ),
    );

String prettyJson(Object? d, [String indent = '']) {
  if (d is Map) {
    if (d.isEmpty) return '{}';
    return '{\n${d.entries.map((e) => '$indent  ${e.key}: ${prettyJson(e.value, '$indent  ')}').join(',\n')}\n$indent}';
  }
  if (d is List) {
    if (d.isEmpty) return '[]';
    return '[\n${d.map((e) => '$indent  ${prettyJson(e, '$indent  ')}').join(',\n')}\n$indent]';
  }
  return d == null ? 'null' : '$d';
}
