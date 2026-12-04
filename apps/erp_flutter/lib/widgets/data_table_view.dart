import 'package:material_ui/material_ui.dart';

import '../l10n/l10n.dart';
import 'common.dart';

/// 표의 열 정의. [value] 는 정렬 · 검색에 쓰는 값, [cell] 은 화면 표시(없으면 [text] · value 문자열).
class Col<T> {
  const Col(this.label, this.value, {this.cell, this.text, this.numeric = false});
  final String label;
  final Object? Function(T row) value;
  final Widget Function(T row)? cell;
  final String Function(T row)? text;
  final bool numeric;

  String display(T row) {
    if (text != null) return text!(row);
    final v = value(row);
    return v == null ? '—' : '$v';
  }
}

enum SortDir { none, asc, desc }

/// 머리 칸을 누를 때마다 오름차순 → 내림차순 → 원래 순서
SortDir nextSort(SortDir d) => d == SortDir.none ? SortDir.asc : (d == SortDir.asc ? SortDir.desc : SortDir.none);

int compareValues(Object? a, Object? b) {
  if (a == null && b == null) return 0;
  if (a == null) return 1; // 빈 값은 뒤로
  if (b == null) return -1;
  if (a is num && b is num) return a.compareTo(b);
  if (a is bool && b is bool) return a == b ? 0 : (a ? -1 : 1);
  final na = num.tryParse('$a'), nb = num.tryParse('$b');
  if (na != null && nb != null) return na.compareTo(nb);
  return '$a'.compareTo('$b');
}

/// 정렬 · 검색 가능한 표. 행 누르기([onTap]) · 행 끝 동작([actions]) · 선택([selected]/[onSelect]).
class DataTableView<T> extends StatefulWidget {
  const DataTableView({
    super.key,
    required this.rows,
    required this.columns,
    this.onTap,
    this.actions,
    this.searchable = true,
    this.empty,
    this.selected,
    this.onSelect,
    this.rowKey,
    this.dense = true,
    this.tableKey,
  });
  final List<T> rows;
  final List<Col<T>> columns;
  final void Function(T row)? onTap;
  final List<Widget> Function(T row)? actions;
  final bool searchable;

  /// 행이 없을 때 문구. 없으면 "데이터가 없습니다"(현재 언어).
  final String? empty;
  final Set<String>? selected;
  final void Function(T row, bool on)? onSelect;
  final String Function(T row)? rowKey;
  final bool dense;
  final Key? tableKey;

  @override
  State<DataTableView<T>> createState() => _DataTableViewState<T>();
}

class _DataTableViewState<T> extends State<DataTableView<T>> {
  int? _sortCol;
  SortDir _dir = SortDir.none;
  String _q = '';

  List<T> get _visible {
    var list = widget.rows;
    if (_q.isNotEmpty) {
      final q = _q.toLowerCase();
      list = list.where((r) => widget.columns.any((c) => c.display(r).toLowerCase().contains(q))).toList();
    }
    if (_sortCol != null && _dir != SortDir.none) {
      final c = widget.columns[_sortCol!];
      final idx = {for (var i = 0; i < list.length; i++) list[i]: i};
      list = [...list]..sort((a, b) {
          final r = compareValues(c.value(a), c.value(b));
          final v = _dir == SortDir.asc ? r : -r;
          return v != 0 ? v : idx[a]!.compareTo(idx[b]!);
        });
    }
    return list;
  }

  void _sortBy(int i) => setState(() {
        if (_sortCol != i) {
          _sortCol = i;
          _dir = SortDir.asc;
        } else {
          _dir = nextSort(_dir);
        }
      });

  /// 머리 칸: 마우스 · 터치 · 키보드(Tab → Enter/Space) 로 정렬. 화면 낭독기는 "열 이름, 정렬 상태, 버튼" 으로 읽는다(1.3.1 · 4.1.2).
  Widget _header(int i) {
    final label = widget.columns[i].label;
    final t = context.l10n;
    final on = _sortCol == i && _dir != SortDir.none;
    final state = !on ? t.tableSortNone : (_dir == SortDir.asc ? t.tableSortAsc : t.tableSortDesc);
    return Semantics(
      button: true,
      label: t.tableColumnSemantics(label),
      value: state,
      hint: t.tableSortHint,
      excludeSemantics: true,
      child: InkWell(
        key: ValueKey('th-$label'),
        onTap: () => _sortBy(i),
        child: ConstrainedBox(
          constraints: const BoxConstraints(minHeight: 48), // 폭은 글자 그대로(표 폭 유지) — 2.5.8 은 24px + 열 간격 20 으로 충족
          child: Row(mainAxisSize: MainAxisSize.min, children: [
            Text(label, style: const TextStyle(fontWeight: FontWeight.w600)),
            if (on) Text(_dir == SortDir.asc ? ' ▲' : ' ▼'),
          ]),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final rows = _visible;
    final t = context.l10n;
    final hasActions = widget.actions != null;
    final sel = widget.selected;
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      if (widget.searchable)
        Padding(
          padding: const EdgeInsets.only(bottom: 8),
          child: Row(children: [
            Expanded(
              child: TextField(
                key: const ValueKey('table-search'),
                decoration: InputDecoration(isDense: true, prefixIcon: const Icon(Icons.search), hintText: t.tableSearchHint),
                onChanged: (v) => setState(() => _q = v.trim()),
              ),
            ),
            const SizedBox(width: 12),
            // 검색 결과 수는 상태 메시지(4.1.3) — 화면 낭독기가 바뀔 때 읽는다
            Semantics(liveRegion: true, child: Text(t.tableCount(rows.length, widget.rows.length), style: Theme.of(context).textTheme.bodySmall)),
          ]),
        ),
      if (rows.isEmpty)
        Padding(padding: const EdgeInsets.all(16), child: Center(child: Text(widget.empty ?? t.tableEmpty)))
      else
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: DataTable(
            key: widget.tableKey,
            showCheckboxColumn: false,
            // 접근성: 머리 칸 · 누를 수 있는 행은 터치 대상 48dp(docs/ACCESSIBILITY_WCAG.md 2.5.8)
            headingRowHeight: 48,
            dataRowMinHeight: widget.dense && widget.onTap == null && sel == null && !hasActions ? 36 : 48,
            dataRowMaxHeight: widget.dense ? 56 : 72,
            columnSpacing: 20,
            columns: [
              if (sel != null) DataColumn(label: Text(t.tableSelectColumn)),
              for (var i = 0; i < widget.columns.length; i++)
                DataColumn(
                  numeric: widget.columns[i].numeric,
                  label: _header(i),
                ),
              // 동작 열: 보이는 글자는 비우고(표 폭 유지) 화면 낭독기 이름만 "동작"(1.3.1)
              if (hasActions) DataColumn(label: Text('', semanticsLabel: t.tableActionsColumn)),
            ],
            rows: [
              for (final r in rows)
                DataRow(
                  onSelectChanged: widget.onTap == null ? null : (_) => widget.onTap!(r),
                  cells: [
                    if (sel != null)
                      DataCell(Checkbox(
                        value: sel.contains(widget.rowKey!(r)),
                        onChanged: (v) => widget.onSelect?.call(r, v ?? false),
                      )),
                    for (final c in widget.columns)
                      DataCell(c.cell != null
                          ? c.cell!(r)
                          : ConstrainedBox(constraints: const BoxConstraints(maxWidth: 360), child: Text(c.display(r), overflow: TextOverflow.ellipsis, maxLines: 2))),
                    if (hasActions) DataCell(Row(mainAxisSize: MainAxisSize.min, children: widget.actions!(r))),
                  ],
                ),
            ],
          ),
        ),
    ]);
  }
}

/// Json 행용 열 축약
Col<Json> jc(String label, String key, {String Function(Object? v)? fmt, bool numeric = false, Widget Function(Json r)? cell}) =>
    Col<Json>(label, (r) => r[key], text: fmt == null ? null : (r) => fmt(r[key]), numeric: numeric, cell: cell);
