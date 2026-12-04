import 'package:flutter_secure_storage/flutter_secure_storage.dart';

/// OIDC 토큰(JSON 한 덩어리) 저장소. Android 는 [SecureTokenStore], 시험은 [MemoryTokenStore].
abstract class TokenStore {
  Future<String?> read();
  Future<void> write(String value);
  Future<void> delete();
}

/// Android: flutter_secure_storage(Android Keystore 로 암호화한 저장소). 일반 SharedPreferences 에 토큰을 두지 않는다.
class SecureTokenStore implements TokenStore {
  SecureTokenStore({FlutterSecureStorage? storage}) : _s = storage ?? const FlutterSecureStorage();

  static const key = 'atom-erp.oidc.native-tokens';
  final FlutterSecureStorage _s;

  @override
  Future<String?> read() => _s.read(key: key);
  @override
  Future<void> write(String value) => _s.write(key: key, value: value);
  @override
  Future<void> delete() => _s.delete(key: key);
}

class MemoryTokenStore implements TokenStore {
  String? value;
  @override
  Future<String?> read() async => value;
  @override
  Future<void> write(String v) async => value = v;
  @override
  Future<void> delete() async => value = null;
}
