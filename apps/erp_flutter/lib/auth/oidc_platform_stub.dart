/// web 이 아닌 플랫폼(Android · 시험): OIDC 리다이렉트 흐름 없음
const bool supported = false;
Uri currentUri() => Uri.parse('http://localhost/');
void redirect(String url) {}
void replaceUrl(String path) {}
final _mem = <String, String>{};
String? sessionGet(String k) => _mem[k];
void sessionSet(String k, String v) => _mem[k] = v;
void sessionRemove(String k) => _mem.remove(k);
