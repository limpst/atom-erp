import 'package:material_ui/material_ui.dart';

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
    this.empty = '데이터가 없습니다',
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
  final String empty;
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

  @override
  Widget build(BuildContext context) {
    final rows = _visible;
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
                decoration: const InputDecoration(isDense: true, prefixIcon: Icon(Icons.search), hintText: '검색(모든 칸)'),
                onChanged: (v) => setState(() => _q = v.trim()),
              ),
            ),
            const SizedBox(width: 12),
            Text('${rows.length} / ${widget.rows.length}건', style: Theme.of(context).textTheme.bodySmall),
          ]),
        ),
      if (rows.isEmpty)
        Padding(padding: const EdgeInsets.all(16), child: Center(child: Text(widget.empty)))
      else
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: DataTable(
            key: widget.tableKey,
            showCheckboxColumn: false,
            headingRowHeight: 40,
            dataRowMinHeight: widget.dense ? 36 : 48,
            dataRowMaxHeight: widget.dense ? 56 : 72,
            columnSpacing: 20,
            columns: [
              if (sel != null) const DataColumn(label: Text('선택')),
              for (var i = 0; i < widget.columns.length; i++)
                DataColumn(
                  numeric: widget.columns[i].numeric,
                  label: InkWell(
                    key: ValueKey('th-${widget.columns[i].label}'),
                    onTap: () => setState(() {
                      if (_sortCol != i) {
                        _sortCol = i;
                        _dir = SortDir.asc;
                      } else {
                        _dir = nextSort(_dir);
                      }
                    }),
                    child: Row(mainAxisSize: MainAxisSize.min, children: [
                      Text(widget.columns[i].label, style: const TextStyle(fontWeight: FontWeight.w600)),
                      if (_sortCol == i && _dir != SortDir.none) Text(_dir == SortDir.asc ? ' ▲' : ' ▼'),
                    ]),
                  ),
                ),
              if (hasActions) const DataColumn(label: Text('')),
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
