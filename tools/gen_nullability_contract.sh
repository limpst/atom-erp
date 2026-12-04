#!/usr/bin/env bash
# docs/NULLABILITY_CONTRACT.md 의 생성 구간(모듈 사이 api + common 공개 port · SPI 의 nullability 표)을 다시 만든다.
# 표는 apps/erp-server 시험 architecture.ApiNullabilityContractTest 가 kotlin-reflect 로 뽑는다(같은 코드가 평소에는 비교만 한다).
# api 의 nullability 를 일부러 바꿨을 때만 돌리고, 바뀐 문서를 코드와 같은 commit 에 넣는다.
# 사용: tools/gen_nullability_contract.sh   (저장소 루트에서. 기본 Gradle 실행기는 ./gradlew, GRADLE=... 로 바꾼다)
set -euo pipefail
cd "$(dirname "$0")/.."
GRADLE=${GRADLE:-./gradlew}
$GRADLE :apps:erp-server:test --tests 'com.atomeng.erp.architecture.ApiNullabilityContractTest' -PupdateNullabilityContract
git --no-pager diff --stat -- docs/NULLABILITY_CONTRACT.md || true
