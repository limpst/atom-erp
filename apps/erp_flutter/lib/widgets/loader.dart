import 'package:material_ui/material_ui.dart';

import 'common.dart';

/// 조회 실패 때 한 번 더 부르나 — 서버 오류(5xx)만 1회. erp-web queryClient 는 연결 실패(status 0)도 다시 불렀지만,
/// Flutter 는 현장 오프라인 화면이 연결 상태를 따로 보고 다시 읽으므로(fld_reconnect_test) 연결 실패는 다시 부르지 않는다. 4xx 는 다시 불러도 같다.
bool shouldRetryLoad(Object e) => e is ProblemError && e.status >= 500;

/// [load] 를 부르고, 실패하면 [shouldRetryLoad] 일 때 [delay] 뒤 한 번만 다시 부른다
Future<T> loadWithRetry<T>(Future<T> Function() load, {Duration delay = const Duration(milliseconds: 500)}) async {
  try {
    return await load();
  } catch (e) {
    if (!shouldRetryLoad(e)) rethrow;
    await Future<void>.delayed(delay);
    return load();
  }
}

/// 서버 조회 1개를 감싸는 부품: 불러오는 중 · 오류(다시 시도) · 결과. [deps] 가 바뀌면 다시 부른다.
class Loader<T> extends StatefulWidget {
  const Loader({super.key, required this.load, required this.builder, this.deps = const []});
  final Future<T> Function() load;
  final Widget Function(BuildContext context, T data, VoidCallback reload) builder;
  final List<Object?> deps;
  @override
  State<Loader<T>> createState() => _LoaderState<T>();
}

class _LoaderState<T> extends State<Loader<T>> {
  late Future<T> _f;

  @override
  void initState() {
    super.initState();
    _f = loadWithRetry(widget.load);
  }

  @override
  void didUpdateWidget(covariant Loader<T> old) {
    super.didUpdateWidget(old);
    if (!_same(old.deps, widget.deps)) _f = loadWithRetry(widget.load);
  }

  static bool _same(List<Object?> a, List<Object?> b) {
    if (a.length != b.length) return false;
    for (var i = 0; i < a.length; i++) {
      if (a[i] != b[i]) return false;
    }
    return true;
  }

  void _reload() => setState(() => _f = widget.load());

  @override
  Widget build(BuildContext context) => FutureBuilder<T>(
        future: _f,
        builder: (context, s) {
          if (s.connectionState != ConnectionState.done) {
            return const Padding(padding: EdgeInsets.all(16), child: Center(child: CircularProgressIndicator()));
          }
          if (s.hasError) return ProblemBox(s.error!, onRetry: _reload);
          return widget.builder(context, s.data as T, _reload);
        },
      );
}
