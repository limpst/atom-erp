import 'package:material_ui/material_ui.dart';

import '../api/labels.dart';
import '../api/models.dart';
import '../l10n/l10n.dart';
import 'common.dart';
import 'loader.dart';

/// 프로젝트 선택(대부분의 모듈 화면 맨 위). 처음 목록을 받으면 첫 프로젝트를 고른다.
class ProjectPicker extends StatelessWidget {
  const ProjectPicker({super.key, required this.value, required this.onChanged, this.label});
  final String? value;
  final ValueChanged<String?> onChanged;

  /// 칸 이름. 없으면 "프로젝트"(현재 언어).
  final String? label;
  @override
  Widget build(BuildContext context) => Loader<List<Project>>(
        load: () => context.api.core.projects(),
        builder: (context, list, _) {
          if (value == null && list.isNotEmpty) {
            WidgetsBinding.instance.addPostFrameCallback((_) => onChanged(list.first.id));
          }
          return SizedBox(
            width: 420,
            child: DropdownButtonFormField<String>(
              key: const ValueKey('project-picker'),
              initialValue: list.any((p) => p.id == value) ? value : null,
              isExpanded: true,
              decoration: InputDecoration(labelText: label ?? context.l10n.projectPickerLabel, isDense: true),
              items: [
                for (final p in list)
                  DropdownMenuItem(value: p.id, child: Text('${p.projectNo} ${p.name} (${lbl(coreProjectStatusLabel, p.status)})', overflow: TextOverflow.ellipsis)),
              ],
              onChanged: onChanged,
            ),
          );
        },
      );
}

/// 미리 받은 Json 목록에서 하나 고르기
class JsonDropdown extends StatelessWidget {
  const JsonDropdown({super.key, required this.items, required this.value, required this.onChanged, required this.label, required this.text, this.idKey = 'id', this.width = 360});
  final List<Json> items;
  final String? value;
  final ValueChanged<String?> onChanged;
  final String label, idKey;
  final String Function(Json) text;
  final double width;
  @override
  Widget build(BuildContext context) => SizedBox(
        width: width,
        child: DropdownButtonFormField<String>(
          initialValue: items.any((x) => '${x[idKey]}' == value) ? value : null,
          isExpanded: true,
          decoration: InputDecoration(labelText: label, isDense: true),
          items: [for (final x in items) DropdownMenuItem(value: '${x[idKey]}', child: Text(text(x), overflow: TextOverflow.ellipsis))],
          onChanged: onChanged,
        ),
      );
}

/// 탭 묶음(화면 안 하위 탭)
class Tabs extends StatelessWidget {
  const Tabs({super.key, required this.tabs, this.initial = 0});
  final Map<String, WidgetBuilder> tabs;
  final int initial;
  @override
  Widget build(BuildContext context) => DefaultTabController(
        length: tabs.length,
        initialIndex: initial.clamp(0, tabs.length - 1),
        child: Builder(builder: (context) {
          final ctrl = DefaultTabController.of(context);
          return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            TabBar(isScrollable: true, tabAlignment: TabAlignment.start, tabs: [for (final t in tabs.keys) Tab(text: t)]),
            const SizedBox(height: 12),
            AnimatedBuilder(
              animation: ctrl,
              builder: (context, _) => tabs.values.elementAt(ctrl.index)(context),
            ),
          ]);
        }),
      );
}
