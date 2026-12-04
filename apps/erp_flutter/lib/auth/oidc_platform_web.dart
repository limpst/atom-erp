import 'package:web/web.dart' as web;

/// web: 브라우저 주소 · 리다이렉트 · sessionStorage(탭을 닫으면 토큰이 지워진다 — erp-web 과 같음)
const bool supported = true;
Uri currentUri() => Uri.parse(web.window.location.href);
void redirect(String url) => web.window.location.assign(url);
void replaceUrl(String path) => web.window.history.replaceState(null, '', path);
String? sessionGet(String k) => web.window.sessionStorage.getItem(k);
void sessionSet(String k, String v) => web.window.sessionStorage.setItem(k, v);
void sessionRemove(String k) => web.window.sessionStorage.removeItem(k);
