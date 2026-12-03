import 'package:erp_flutter/features/hrq/standard_workplace_page.dart';
import 'package:flutter_test/flutter_test.dart';

/// 표준사업장 판정 문구(서버 V0072 법령 대조 — 필요 인원 required · 중증 구간 행) 단위 시험. 합성 값만.
void main() {
  group('표준사업장 판정 문구(V0072)', () {
    test('장애인 비율은 필요 인원(소수점 버림)을 함께 보인다, required 가 없으면 옛 문구', () {
      expect(
        swCheckValue({'code': 'MIN_DISABLED_RATIO', 'actual': 0.28, 'threshold': '0.3', 'required': 7}),
        '28.0 % · 필요 7명 (기준 30.0 %, 소수점 버림)',
      );
      expect(swCheckValue({'code': 'MIN_DISABLED_RATIO', 'actual': 0.44, 'threshold': '0.3'}), '44.0 % (기준 30.0 % 이상)');
    });

    test('중증장애인 수는 상시근로자 대비 필요 인원으로 보인다, 구간 규칙이 없으면 —', () {
      expect(
        swCheckValue({'code': 'MIN_SEVERE_COUNT_RATIO', 'actual': 14, 'threshold': '0.1', 'required': 15}),
        '14명 (필요 15명 · 상시근로자 × 10.0 % + 구간 가산)',
      );
      expect(swCheckValue({'code': 'MIN_SEVERE_COUNT_RATIO', 'actual': 6}), '6명 (필요 —명 · 상시근로자 × — + 구간 가산)');
      expect(swCheckLabels['MIN_SEVERE_COUNT_RATIO'], '중증장애인 수(상시근로자 대비)');
    });

    test('규칙 행의 상시근로자 구간 표시', () {
      expect(swHeadcountBand({'headcountMin': 0, 'headcountMax': 100}), '0~99명');
      expect(swHeadcountBand({'headcountMin': 100, 'headcountMax': 300}), '100~299명');
      expect(swHeadcountBand({'headcountMin': 300, 'headcountMax': null}), '300명 이상');
      expect(swHeadcountBand({'headcountMin': 0, 'headcountMax': null}), '');
      expect(swHeadcountBand({'code': 'MIN_WAGE_HOURLY'}), '');
    });
  });
}
