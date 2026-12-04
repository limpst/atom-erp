#!/usr/bin/env sh
# =====================================================================
# atom-erp 운영 기동 전 점검 (preflight) — run-erp.sh 를 부르기 전에 돌린다. 하나라도 FAIL 이면 exit 1.
#  점검 5묶음:
#   1) 환경변수 — 필수값 · 금지값 · 길이(비밀값은 값 · 길이를 출력하지 않는다)
#   2) DB 확장 — ltree · pg_trgm · btree_gist (+ SPRING_PROFILES_INCLUDE 에 postgis 면 postgis) 사용 가능 · 설치 권한
#   3) 마이그레이션 상태 — core.flyway_schema_history: 실패 행 0 · DB 가 배포본보다 새롭지 않음 · postgis 설치 시점 결정 일치
#   4) Keycloak — realm atom-internal · atom-portal 의 discovery issuer 가 KEYCLOAK_URL/realms/<realm> 과 같음, audience 매퍼
#   5) S3 Object Lock — 버킷 6개 존재, WORM 버킷 3개(field-original · drawings · reports)는 Object Lock Enabled
#  비밀값 처리: DB 비밀번호는 psql 의 PGPASSWORD 환경변수로만, S3 키는 curl 설정을 stdin(-K -)으로만 넘긴다 — 명령줄 · 출력에 없다.
#
# 사용:
#   ATOM_ENV_FILE=/etc/atom-erp/erp.env deploy/prod/preflight.sh             전체 점검(DB · Keycloak · S3 접속)
#   deploy/prod/preflight.sh --offline                                          환경변수 · 배포본만(접속 점검은 SKIP)
# 대역(시험 · 드라이런): ATOM_PREFLIGHT_PSQL · ATOM_PREFLIGHT_CURL 로 psql · curl 대신 쓸 실행 파일을 준다
#   (apps/erp-server 시험 ProdPreflightScriptTest 가 가짜 psql · curl 로 이 스크립트를 돌린다).
# 배포본 마이그레이션 목록: $ATOM_ERP_HOME/lib/*.jar(unzip 또는 jar) → 없으면 이 스크립트 옆 저장소 소스(modules/*).
# =====================================================================
set -u

OFFLINE=0
for a in "$@"; do
  case "$a" in
    --offline) OFFLINE=1 ;;
    -h|--help) sed -n '2,20p' "$0"; exit 0 ;;
    *) echo "preflight.sh: 모르는 인자: $a (--offline 만 받는다)" >&2; exit 64 ;;
  esac
done

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
REPO_ROOT=$(CDPATH= cd -- "$SCRIPT_DIR/../.." && pwd)

ENV_FILE="${ATOM_ENV_FILE:-/etc/atom-erp/erp.env}"
if [ -f "$ENV_FILE" ]; then
  set -a
  # shellcheck disable=SC1090
  . "$ENV_FILE"
  set +a
  ENV_FILE_NOTE="환경 파일 읽음: $ENV_FILE"
else
  ENV_FILE_NOTE="환경 파일 없음($ENV_FILE) — 플랫폼 환경변수만 본다"
fi

PSQL="${ATOM_PREFLIGHT_PSQL:-psql}"
CURL="${ATOM_PREFLIGHT_CURL:-curl}"
TMP=$(mktemp -d "${TMPDIR:-/tmp}/atom-preflight.XXXXXX") || { echo "mktemp 실패" >&2; exit 1; }
trap 'rm -rf "$TMP"' EXIT INT TERM

FAILS=0
WARNS=0
pass() { echo "[PASS] $*"; }
fail() { echo "[FAIL] $*"; FAILS=$((FAILS + 1)); }
warn() { echo "[WARN] $*"; WARNS=$((WARNS + 1)); }
info() { echo "[INFO] $*"; }
skip() { echo "[SKIP] $*"; }

# 값의 바이트 수(UTF-8) — 값은 출력하지 않는다
bytes() { printf '%s' "$1" | wc -c | tr -d ' '; }
# 쉼표 · 공백 목록에 단어가 있는지
has_word() { echo ",$1," | tr ' ' ',' | grep -q ",$2,"; }
# 0 을 뗀 정수(빈 값 = 0)
num() { v=$(echo "$1" | sed 's/^0*//'); echo "${v:-0}"; }

echo "== atom-erp preflight ($(date -u +%Y-%m-%dT%H:%M:%SZ)) =="
info "$ENV_FILE_NOTE"

# ---------------------------------------------------------------------
# 1) 환경변수
# ---------------------------------------------------------------------
echo "-- 1) 환경변수"
# 운영 기동에 반드시 있어야 하는 값(비어 있으면 FAIL). 이 목록은 erp.env.example 과 같아야 한다(DeployLauncherPolicyTest).
REQUIRED_VARS="PG_HOST PG_PORT PG_DB PG_APP_USER PG_APP_PASSWORD KEYCLOAK_URL ATOM_SECURITY_AUDIENCES ATOM_EVIDENCE_S3_ENDPOINT ATOM_EVIDENCE_S3_REGION ATOM_EVIDENCE_S3_ACCESS_KEY ATOM_EVIDENCE_S3_SECRET_KEY ATOM_FCD_TOKEN_HMAC_V1 ATOM_PII_KEY_V1 GOTENBERG_URL"
for v in $REQUIRED_VARS; do
  eval "val=\${$v:-}"
  if [ -z "$val" ]; then
    fail "$v 가 비어 있다"
  else
    pass "$v 있음"
  fi
done

# CMN-13: 개발 기본 비밀번호 금지
if [ "${PG_APP_PASSWORD:-}" = "atom_app_local" ]; then
  fail "PG_APP_PASSWORD 가 개발 기본값이다(CMN-13)"
fi
# FCD-01: 카드 토큰 HMAC 키 — 개발 키 금지 · 32바이트 이상(CardService.requireUsableKey)
if [ -n "${ATOM_FCD_TOKEN_HMAC_V1:-}" ]; then
  if [ "$ATOM_FCD_TOKEN_HMAC_V1" = "dev-only-not-a-secret-v1" ] || [ "$(bytes "$ATOM_FCD_TOKEN_HMAC_V1")" -lt 32 ]; then
    fail "ATOM_FCD_TOKEN_HMAC_V1 이 개발 키이거나 32바이트 미만이다(FCD-01)"
  else
    pass "ATOM_FCD_TOKEN_HMAC_V1 길이 32바이트 이상"
  fi
fi
# BR-HRQ-010: 민감정보(장애 정도) 암호화 키 — base64 로 32바이트(AES-256) · 개발 시험 키 금지(PiiCipher.requireUsableKeys)
if [ -n "${ATOM_PII_KEY_V1:-}" ]; then
  pii_len=$(printf '%s' "$ATOM_PII_KEY_V1" | base64 -d 2>/dev/null | wc -c | tr -d ' ')
  if [ "$ATOM_PII_KEY_V1" = "YXRvbS1kZXYtdGVzdC1vbmx5LXBpaS1rZXktMDAwMSE=" ] || [ "${pii_len:-0}" -ne 32 ]; then
    fail "ATOM_PII_KEY_V1 이 개발 시험 키이거나 base64 32바이트가 아니다(BR-HRQ-010)"
  else
    pass "ATOM_PII_KEY_V1 base64 32바이트"
  fi
fi
# AIP-06: 워커를 켜면 공유 비밀 32바이트 이상
if [ -n "${ATOM_AIP_WORKER_URL:-}" ]; then
  if [ "$(bytes "${ATOM_AIP_WORKER_SECRET:-}")" -lt 32 ]; then
    fail "ATOM_AIP_WORKER_URL 이 있는데 ATOM_AIP_WORKER_SECRET 이 비었거나 32바이트 미만이다(AIP-06)"
  else
    pass "AIP 워커 공유 비밀 32바이트 이상"
  fi
else
  warn "ATOM_AIP_WORKER_URL 없음 — AI 작업(QAR 검토 · AIP Job)은 꺼진 채로 기동한다"
fi
# G2B 수집을 켜면 서비스 키 필요
case "${ATOM_SAL_G2B_COLLECT:-false}" in
  true|TRUE|True)
    if [ -z "${G2B_SERVICE_KEY:-}" ]; then fail "ATOM_SAL_G2B_COLLECT=true 인데 G2B_SERVICE_KEY 가 비어 있다"; else pass "G2B 서비스 키 있음"; fi ;;
esac
if [ -z "${FCD_AIP_URL:-}" ]; then
  warn "FCD_AIP_URL 없음 — 카드 이상거래 맥락 점수는 스텁(L3 DISABLED)으로 돈다"
fi

# 금지값 — 운영 가드를 끄는 설정
case "${ATOM_SECURITY_ENABLED:-true}" in
  false|FALSE|False) fail "ATOM_SECURITY_ENABLED=false — 헤더 인증 스텁은 운영 금지(CMN-04)" ;;
esac
if has_word "${SPRING_PROFILES_INCLUDE:-}" "local-noauth"; then
  fail "SPRING_PROFILES_INCLUDE 에 local-noauth — 운영 금지(CMN-04)"
fi
if [ -n "${ATOM_EVIDENCE_STORE:-}" ] && [ "$ATOM_EVIDENCE_STORE" != "s3" ]; then
  fail "ATOM_EVIDENCE_STORE=$ATOM_EVIDENCE_STORE — 운영 증거 저장소는 s3(Object Lock)만(CMN-07)"
fi
case "${ATOM_EVIDENCE_ALLOW_LOCAL_IN_PROD:-false}" in
  true|TRUE|True) fail "ATOM_EVIDENCE_ALLOW_LOCAL_IN_PROD=true — 이 구성안은 Object Lock 저장소를 요구한다(CMN-07)" ;;
esac
if [ -n "${SPRING_PROFILES_ACTIVE:-}" ] && [ "$SPRING_PROFILES_ACTIVE" != "prod" ]; then
  warn "SPRING_PROFILES_ACTIVE=$SPRING_PROFILES_ACTIVE — run-erp.sh 가 prod 로 덮어쓴다. 환경 파일에서 지운다(CMN-04)"
fi
case "${PG_PORT:-5432}" in
  ''|*[!0-9]*) fail "PG_PORT 가 숫자가 아니다" ;;
esac

# 주소 형식 — 운영은 https
case "${KEYCLOAK_URL:-}" in
  '') ;;
  https://localhost*|https://127.*|http://localhost*|http://127.*) fail "KEYCLOAK_URL 이 루프백 주소다 — 토큰 issuer 가 사용자 화면과 달라진다" ;;
  https://*) pass "KEYCLOAK_URL 은 https" ;;
  *) fail "KEYCLOAK_URL 은 https:// 여야 한다" ;;
esac
case "${ATOM_EVIDENCE_S3_ENDPOINT:-}" in
  '') ;;
  https://*) pass "ATOM_EVIDENCE_S3_ENDPOINT 는 https" ;;
  *) fail "ATOM_EVIDENCE_S3_ENDPOINT 는 https:// 여야 한다" ;;
esac
# 보존 기간(선택, 기본 3650d) — 5년(1825일) 미만이면 FAIL
if [ -n "${ATOM_EVIDENCE_S3_RETENTION:-}" ]; then
  d=$(echo "$ATOM_EVIDENCE_S3_RETENTION" | sed -n 's/^\([0-9][0-9]*\)d$/\1/p')
  if [ -z "$d" ]; then
    warn "ATOM_EVIDENCE_S3_RETENTION 형식을 읽지 못했다(예: 3650d) — 손으로 확인"
  elif [ "$d" -lt 1825 ]; then
    fail "ATOM_EVIDENCE_S3_RETENTION=${d}d — 5년(1825d) 미만"
  else
    pass "Object Lock 보존 기간 ${d}d"
  fi
else
  pass "Object Lock 보존 기간 기본 3650d(10년)"
fi

# 배포본 마이그레이션 목록 → "버전 종류" 줄(종류 = base · ext)
shipped_list() {
  lib="${ATOM_ERP_HOME:-/opt/atom-erp}/lib"
  found=0
  if [ -d "$lib" ]; then
    for j in "$lib"/*.jar; do
      [ -f "$j" ] || continue
      if command -v unzip >/dev/null 2>&1; then
        unzip -Z1 "$j" 2>/dev/null
      elif command -v jar >/dev/null 2>&1; then
        jar tf "$j" 2>/dev/null
      fi
      found=1
    done
  fi
  if [ "$found" = 0 ] && [ -d "$REPO_ROOT/modules" ]; then
    (cd "$REPO_ROOT" && find modules -path '*/src/main/resources/db/migration*' -name 'V*.sql' 2>/dev/null)
  fi
}
shipped_list | sed -n 's#.*db/migration\(-ext\)\{0,1\}/\(.*/\)\{0,1\}V\([0-9][0-9]*\)__.*\.sql$#\3 \1#p' \
  | awk '{ print $1, ($2 == "-ext" ? "ext" : "base") }' | sort -u > "$TMP/shipped"
SHIPPED_N=$(wc -l < "$TMP/shipped" | tr -d ' ')
if [ "$SHIPPED_N" -eq 0 ]; then
  fail "배포본 마이그레이션 목록을 찾지 못했다(ATOM_ERP_HOME/lib 의 jar 또는 저장소 modules/)"
  SHIPPED_MAX=0
else
  SHIPPED_MAX=$(awk '{ v = $1 + 0; if (v > m) m = v } END { print m + 0 }' "$TMP/shipped")
  pass "배포본 마이그레이션 ${SHIPPED_N}개, 최대 V$(printf '%04d' "$SHIPPED_MAX")"
fi
WANT_POSTGIS=0
if has_word "${SPRING_PROFILES_INCLUDE:-}" "postgis"; then WANT_POSTGIS=1; fi

# ---------------------------------------------------------------------
# 2) · 3) DB
# ---------------------------------------------------------------------
psql_q() {
  PGPASSWORD="${PG_APP_PASSWORD:-}" PGCONNECT_TIMEOUT="${PGCONNECT_TIMEOUT:-10}" \
    "$PSQL" -X -q -A -t -v ON_ERROR_STOP=1 -h "${PG_HOST:-}" -p "${PG_PORT:-5432}" -U "${PG_APP_USER:-}" -d "${PG_DB:-}" \
    -c "$1" 2> "$TMP/psql.err"
}

echo "-- 2) DB 확장 · 3) 마이그레이션 상태"
if [ "$OFFLINE" = 1 ]; then
  skip "DB 접속 점검(--offline)"
elif [ -z "${PG_HOST:-}" ] || [ -z "${PG_APP_PASSWORD:-}" ]; then
  fail "DB 접속 정보가 없어 확장 · 마이그레이션을 점검하지 못했다"
else
  EXT_SQL="SELECT 'ext:' || a.name || ':' || coalesce(a.installed_version, '') || ':' ||
 coalesce((SELECT bool_or(v.trusted)::text FROM pg_available_extension_versions v WHERE v.name = a.name), 'false')
 FROM pg_available_extensions a WHERE a.name IN ('ltree','pg_trgm','btree_gist','postgis')
UNION ALL SELECT 'super:' || rolsuper::text FROM pg_roles WHERE rolname = current_user
UNION ALL SELECT 'dbcreate:' || has_database_privilege(current_database(), 'CREATE')::text
UNION ALL SELECT 'server:' || current_setting('server_version_num')"
  if ! psql_q "$EXT_SQL" > "$TMP/ext"; then
    fail "DB 접속 · 조회 실패: $(head -n 1 "$TMP/psql.err")"
  else
    pass "DB 접속(${PG_HOST}:${PG_PORT:-5432}/${PG_DB:-})"
    ver=$(sed -n 's/^server://p' "$TMP/ext")
    if [ -z "$ver" ] || [ "$ver" -lt 130000 ]; then
      fail "PostgreSQL 13 이상 필요(trusted 확장) — server_version_num=${ver:-?}"
    elif [ "$ver" -lt 160000 ]; then
      warn "PostgreSQL ${ver} — 시험은 16 기준이다"
    else
      pass "PostgreSQL server_version_num=${ver}"
    fi
    super=$(sed -n 's/^super://p' "$TMP/ext")
    dbcreate=$(sed -n 's/^dbcreate://p' "$TMP/ext")
    NEED_EXT="ltree pg_trgm btree_gist"
    [ "$WANT_POSTGIS" = 1 ] && NEED_EXT="$NEED_EXT postgis"
    for e in $NEED_EXT; do
      line=$(grep "^ext:$e:" "$TMP/ext" || true)
      if [ -z "$line" ]; then
        fail "확장 $e 를 이 DB 서버에서 쓸 수 없다(pg_available_extensions 에 없음)"
        continue
      fi
      installed=$(echo "$line" | cut -d: -f3)
      trusted=$(echo "$line" | cut -d: -f4)
      if [ -n "$installed" ]; then
        pass "확장 $e 설치됨($installed)"
      elif [ "$super" = "true" ]; then
        pass "확장 $e 사용 가능 — 첫 마이그레이션이 CREATE EXTENSION(superuser)"
      elif [ "$trusted" = "true" ] && [ "$dbcreate" = "true" ]; then
        pass "확장 $e 사용 가능 — trusted 확장, DB CREATE 권한 있음"
      else
        fail "확장 $e 미설치이고 앱 계정이 만들 권한이 없다 — DB 관리자가 먼저 CREATE EXTENSION $e"
      fi
    done

    if ! psql_q "SELECT 'hist:' || (to_regclass('core.flyway_schema_history') IS NOT NULL)::text" > "$TMP/hist"; then
      fail "마이그레이션 이력 조회 실패: $(head -n 1 "$TMP/psql.err")"
    elif grep -q '^hist:false' "$TMP/hist"; then
      info "core.flyway_schema_history 없음 — 새 DB. 기동 때 Flyway 가 V0001~V$(printf '%04d' "$SHIPPED_MAX") 를 적용한다"
      if [ "$WANT_POSTGIS" = 1 ]; then
        info "postgis 프로필로 설치한다 — 설치 뒤 바꿀 수 없다(README 마이그레이션 규칙 6)"
      else
        info "postgis 없이 설치한다 — 설치 뒤 켤 수 없다(README 마이그레이션 규칙 6)"
      fi
    elif ! psql_q "SELECT 'row:' || version || ':' || success::text FROM core.flyway_schema_history WHERE version IS NOT NULL ORDER BY installed_rank" > "$TMP/rows"; then
      fail "마이그레이션 이력 조회 실패: $(head -n 1 "$TMP/psql.err")"
    else
      failed=$(grep -c ':false$' "$TMP/rows" || true)
      if [ "$failed" -gt 0 ]; then
        fail "실패한 마이그레이션 ${failed}건 — flyway repair 전에는 기동하지 않는다: $(grep ':false$' "$TMP/rows" | cut -d: -f2 | tr '\n' ' ')"
      else
        pass "실패한 마이그레이션 없음"
      fi
      applied_max=0
      have_ext=0
      for v in $(cut -d: -f2 "$TMP/rows"); do
        n=$(num "$v")
        [ "$n" -gt "$applied_max" ] && applied_max=$n
        if awk -v n="$n" '$2 == "ext" && $1 + 0 == n { f = 1 } END { exit f ? 0 : 1 }' "$TMP/shipped"; then have_ext=1; fi
      done
      if [ "$applied_max" -gt "$SHIPPED_MAX" ]; then
        fail "DB 마이그레이션 V$(printf '%04d' "$applied_max") 가 배포본 최대 V$(printf '%04d' "$SHIPPED_MAX") 보다 새롭다 — 옛 배포본으로 되돌린 것"
      else
        pending=$(awk -v m="$applied_max" -v p="$WANT_POSTGIS" '$1 + 0 > m && ($2 == "base" || p == 1)' "$TMP/shipped" | wc -l | tr -d ' ')
        pass "적용 최대 V$(printf '%04d' "$applied_max"), 기동 때 적용할 새 마이그레이션 ${pending}개"
      fi
      if [ "$have_ext" != "$WANT_POSTGIS" ]; then
        if [ "$have_ext" = 1 ]; then
          fail "DB 는 postgis 프로필로 설치됐는데 SPRING_PROFILES_INCLUDE 에 postgis 가 없다 — validate 실패로 기동하지 않는다"
        else
          fail "DB 는 postgis 없이 설치됐는데 SPRING_PROFILES_INCLUDE 에 postgis 가 있다 — 설치 뒤 켜기 금지(README 규칙 6)"
        fi
      else
        pass "postgis 프로필 설치 시점 결정과 일치(postgis=$WANT_POSTGIS)"
      fi
    fi
  fi
fi

# ---------------------------------------------------------------------
# 4) Keycloak
# ---------------------------------------------------------------------
http_get() { # $1 = URL, $2 = 본문 파일 → HTTP 코드 출력
  c=$("$CURL" -sS -o "$2" -w '%{http_code}' --max-time 15 "$1" 2> "$TMP/curl.err") || true
  echo "${c:-000}" | cut -c1-3
}
s3_req() { # $1 = HEAD|GET, $2 = URL, $3 = 본문 파일 → HTTP 코드. 자격 증명은 stdin 설정으로만
  if [ "$1" = HEAD ]; then m="-I"; else m=""; fi
  ak=$(printf '%s' "${ATOM_EVIDENCE_S3_ACCESS_KEY:-}" | sed 's/[\\"]/\\&/g')
  sk=$(printf '%s' "${ATOM_EVIDENCE_S3_SECRET_KEY:-}" | sed 's/[\\"]/\\&/g')
  c=$(printf 'user = "%s:%s"\n' "$ak" "$sk" \
    | "$CURL" -sS $m -o "$3" -w '%{http_code}' --max-time 15 \
        --aws-sigv4 "aws:amz:${ATOM_EVIDENCE_S3_REGION:-us-east-1}:s3" -K - "$2" 2> "$TMP/curl.err") || true
  echo "${c:-000}" | cut -c1-3
}

echo "-- 4) Keycloak issuer · audience"
KC="${KEYCLOAK_URL%/}"
if [ -n "${ATOM_SECURITY_AUDIENCES:-}" ]; then
  for aud in $(echo "$ATOM_SECURITY_AUDIENCES" | tr ',' ' '); do
    if ls "$REPO_ROOT"/deploy/keycloak/*-realm.json >/dev/null 2>&1; then
      n=$(grep -l "\"included.custom.audience\": \"$aud\"" "$REPO_ROOT"/deploy/keycloak/*-realm.json 2>/dev/null | wc -l | tr -d ' ')
      if [ "$n" -ge 2 ]; then
        pass "audience $aud — realm export 두 개에 audience 매퍼 있음"
      else
        warn "audience $aud — realm export 의 audience 매퍼와 다르다. 운영 realm 매퍼를 함께 바꿨는지 확인"
      fi
    fi
  done
fi
if [ "$OFFLINE" = 1 ]; then
  skip "Keycloak 접속 점검(--offline)"
elif [ -z "$KC" ]; then
  fail "KEYCLOAK_URL 이 없어 issuer 를 점검하지 못했다"
else
  for realm in atom-internal atom-portal; do
    code=$(http_get "$KC/realms/$realm/.well-known/openid-configuration" "$TMP/oidc-$realm.json")
    if [ "$code" != "200" ]; then
      fail "realm $realm discovery HTTP $code: $(head -n 1 "$TMP/curl.err" 2>/dev/null)"
      continue
    fi
    iss=$(tr -d '\n' < "$TMP/oidc-$realm.json" | sed -n 's/.*"issuer"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p')
    if [ "$iss" = "$KC/realms/$realm" ]; then
      pass "realm $realm issuer 일치"
    else
      fail "realm $realm issuer 불일치 — 기대 $KC/realms/$realm, 실제 ${iss:-없음}"
    fi
    if grep -q '"jwks_uri"' "$TMP/oidc-$realm.json"; then
      pass "realm $realm jwks_uri 있음"
    else
      fail "realm $realm discovery 에 jwks_uri 없음"
    fi
  done
fi

# ---------------------------------------------------------------------
# 5) S3 Object Lock
# ---------------------------------------------------------------------
echo "-- 5) S3 Object Lock"
EP="${ATOM_EVIDENCE_S3_ENDPOINT%/}"
PREFIX="${ATOM_EVIDENCE_S3_BUCKET_PREFIX:-}"
if [ "$OFFLINE" = 1 ]; then
  skip "S3 접속 점검(--offline)"
elif [ -z "$EP" ] || [ -z "${ATOM_EVIDENCE_S3_ACCESS_KEY:-}" ] || [ -z "${ATOM_EVIDENCE_S3_SECRET_KEY:-}" ]; then
  fail "S3 접속 정보가 없어 Object Lock 을 점검하지 못했다"
else
  # common-evidence Buckets: 전체 6개, WORM(Object Lock) 3개
  for b in field-original field-derived drawings reports ai-datasets temp-upload; do
    bucket="$PREFIX$b"
    code=$(s3_req HEAD "$EP/$bucket" "$TMP/head-$b")
    if [ "$code" != "200" ]; then
      fail "버킷 $bucket 없음 또는 접근 불가(HTTP $code)"
      continue
    fi
    pass "버킷 $bucket 있음"
    case "$b" in
      field-original|drawings|reports)
        code=$(s3_req GET "$EP/$bucket?object-lock=" "$TMP/lock-$b.xml")
        if [ "$code" = "200" ] && tr -d ' \n\r\t' < "$TMP/lock-$b.xml" | grep -q '<ObjectLockEnabled>Enabled</ObjectLockEnabled>'; then
          pass "버킷 $bucket Object Lock Enabled(앱이 객체마다 COMPLIANCE 보존을 건다)"
        else
          fail "버킷 $bucket Object Lock 꺼짐 또는 조회 실패(HTTP $code) — Object Lock 을 켜고 버킷을 다시 만든다(CMN-07)"
        fi ;;
    esac
  done
fi

echo "== 결과: FAIL ${FAILS} · WARN ${WARNS} =="
if [ "$FAILS" -gt 0 ]; then
  echo "운영 기동 중단 — FAIL 을 고친 뒤 다시 돌린다."
  exit 1
fi
if [ "$OFFLINE" = 1 ]; then
  echo "오프라인 점검 통과 — 운영 기동 전에는 --offline 없이 한 번 더 돌린다."
else
  echo "점검 통과 — deploy/prod/run-erp.sh 로 기동한다."
fi
exit 0
