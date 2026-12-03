#!/usr/bin/env sh
# =====================================================================
# atom-erp DB 덤프 복원 · 복원 시험 (분기 1회, 절차: deploy/prod/backup/README.md)
#  흐름:
#   1) 매니페스트 · 암호화 덤프 가져오기 — S3(읽기 전용 키, --key) 또는 로컬 폴더(--local)
#   2) 암호화 파일 크기 · sha256 = 매니페스트 → 복호화(오프라인 개인키를 이 시험 동안만) → 평문 sha256 = 매니페스트
#   3) 대상 DB 안전 확인 — 이름이 restore_ 로 시작 · 운영 DB(PG_HOST/PG_DB)와 다름 · 비어 있음(사용자 표 0개)
#   4) pg_restore --no-owner --no-privileges --exit-on-error → 확인:
#      Flyway 최신 버전 = 매니페스트 · core.audit_verify_chain() = NULL(해시 체인 정상) · audit_log 행 수 ≥ 매니페스트 ·
#      표마다 정확한 행 수를 보고서 파일에 적는다
#  임시 DB 는 지우지 않는다 — 결과를 사람이 본 뒤 직접 DROP 한다. 평문 덤프 · 개인키 사본은 끝나면 지운다.
#
# 사용:
#   deploy/prod/backup/restore-test.sh --key pg-dump/atom_erp/2026/12/atom_erp-20261201T030000Z.manifest.json
#   deploy/prod/backup/restore-test.sh --local /media/usb/atom_erp-20261201T030000Z     (<이름>.manifest.json · .dump.age|gpg)
# 환경변수(값은 출력하지 않는다):
#   RESTORE_PG_HOST · RESTORE_PG_PORT · RESTORE_PG_DB(restore_ 로 시작) · RESTORE_PG_USER · RESTORE_PG_PASSWORD
#   ATOM_RESTORE_S3_ENDPOINT · _REGION · _BUCKET · _ACCESS_KEY · _SECRET_KEY  (읽기 전용 키, --key 일 때)
#   ATOM_RESTORE_AGE_IDENTITY(age 개인키 파일) 또는 ATOM_RESTORE_GPG_HOME(개인키가 든 GNUPGHOME)
#   ATOM_RESTORE_REPORT_DIR(보고서 폴더, 기본 현재 폴더) · PG_HOST · PG_DB(운영 — 대상과 같으면 거부)
# 대역(시험): ATOM_BACKUP_PG_RESTORE · _PSQL · _AGE · _GPG · _CURL
# 종료 코드: 0 통과 · 1 실패 · 64 인자 · 대상 DB 오류
# =====================================================================
set -u

MODE=""; SRC=""
while [ $# -gt 0 ]; do
  case "$1" in
    --key|--local)
      [ $# -ge 2 ] || { echo "restore-test.sh: $1 값 없음" >&2; exit 64; }
      MODE=${1#--}; SRC="$2"; shift 2 ;;
    -h|--help) sed -n '2,27p' "$0"; exit 0 ;;
    *) echo "restore-test.sh: 모르는 인자: $1 (--key <매니페스트 키> | --local <경로 앞부분>)" >&2; exit 64 ;;
  esac
done
[ -n "$MODE" ] && [ -n "$SRC" ] || { echo "restore-test.sh: --key 또는 --local 이 필요하다" >&2; exit 64; }

ENV_FILE="${ATOM_ENV_FILE:-/etc/atom-erp/restore.env}"
if [ -f "$ENV_FILE" ]; then
  set -a
  # shellcheck disable=SC1090
  . "$ENV_FILE"
  set +a
fi

PG_RESTORE="${ATOM_BACKUP_PG_RESTORE:-pg_restore}"
PSQL="${ATOM_BACKUP_PSQL:-psql}"
AGE="${ATOM_BACKUP_AGE:-age}"
GPG="${ATOM_BACKUP_GPG:-gpg}"
CURL="${ATOM_BACKUP_CURL:-curl}"

umask 077
TMP=$(mktemp -d "${TMPDIR:-/tmp}/atom-restore.XXXXXX") || { echo "mktemp 실패" >&2; exit 1; }
trap 'rm -rf "$TMP"' EXIT INT TERM

FAILS=0
pass() { echo "[PASS] $*"; }
fail() { echo "[FAIL] $*"; FAILS=$((FAILS + 1)); }
info() { echo "[INFO] $*"; }
die() { fail "$*"; echo "== RESTORE TEST FAIL (FAIL $FAILS) =="; exit 1; }
sha256() { if command -v sha256sum >/dev/null 2>&1; then sha256sum "$1" | cut -d' ' -f1; else shasum -a 256 "$1" | cut -d' ' -f1; fi; }
fsize() { wc -c < "$1" | tr -d ' '; }
# 한 줄에 필드 하나인 매니페스트에서 값 읽기
mf() { sed -n "s/^ *\"$1\": *\"\{0,1\}\([^\",]*\)\"\{0,1\},\{0,1\} *$/\1/p" "$MANI" | head -n 1; }

echo "== atom-erp DB 복원 시험 ($(date -u +%Y-%m-%dT%H:%M:%SZ)) =="

# ---------------------------------------------------------------------
# 3) 대상 DB 안전 확인(먼저 — 잘못된 대상이면 아무것도 내려받지 않는다)
# ---------------------------------------------------------------------
T_HOST="${RESTORE_PG_HOST:-}"; T_PORT="${RESTORE_PG_PORT:-5432}"; T_DB="${RESTORE_PG_DB:-}"; T_USER="${RESTORE_PG_USER:-}"
if [ -z "$T_HOST" ] || [ -z "$T_DB" ] || [ -z "$T_USER" ] || [ -z "${RESTORE_PG_PASSWORD:-}" ]; then
  echo "[FAIL] RESTORE_PG_HOST · RESTORE_PG_DB · RESTORE_PG_USER · RESTORE_PG_PASSWORD 가 필요하다"; exit 64
fi
case "$T_DB" in
  restore_*) ;;
  *) echo "[FAIL] RESTORE_PG_DB=$T_DB — 복원 대상 DB 이름은 restore_ 로 시작해야 한다(운영 DB 덮어쓰기 방지)"; exit 64 ;;
esac
if [ "$T_HOST" = "${PG_HOST:-}" ] && [ "$T_DB" = "${PG_DB:-}" ]; then
  echo "[FAIL] 복원 대상이 운영 DB(PG_HOST/PG_DB)와 같다"; exit 64
fi
export PGPASSWORD="$RESTORE_PG_PASSWORD"
export PGCONNECT_TIMEOUT="${PGCONNECT_TIMEOUT:-15}"
q() { "$PSQL" -h "$T_HOST" -p "$T_PORT" -U "$T_USER" -d "$T_DB" -w -X -At -v ON_ERROR_STOP=1 -c "$1" 2> "$TMP/psql.err"; }
if ! n=$(q "SELECT count(*) FROM information_schema.tables WHERE table_schema NOT IN ('pg_catalog','information_schema')"); then
  echo "[FAIL] 대상 DB 접속 실패: $(head -n 1 "$TMP/psql.err" | cut -c1-200)"; exit 64
fi
if [ "${n:-1}" != 0 ]; then
  echo "[FAIL] 대상 DB $T_DB 가 비어 있지 않다(표 ${n}개) — 새 임시 DB 를 만든다"; exit 64
fi
pass "대상 DB $T_DB 비어 있음(운영 DB 아님)"

# ---------------------------------------------------------------------
# 1) 가져오기
# ---------------------------------------------------------------------
echo "-- 1) 가져오기($MODE)"
MANI="$TMP/manifest.json"
if [ "$MODE" = local ]; then
  [ -f "$SRC.manifest.json" ] || die "매니페스트 없음: $SRC.manifest.json"
  cp "$SRC.manifest.json" "$MANI"
else
  case "${ATOM_RESTORE_S3_ENDPOINT:-}" in https://*) ;; *) die "ATOM_RESTORE_S3_ENDPOINT 는 https:// 여야 한다" ;; esac
  [ -n "${ATOM_RESTORE_S3_BUCKET:-}" ] && [ -n "${ATOM_RESTORE_S3_ACCESS_KEY:-}" ] && [ -n "${ATOM_RESTORE_S3_SECRET_KEY:-}" ] \
    || die "ATOM_RESTORE_S3_BUCKET · _ACCESS_KEY · _SECRET_KEY 가 필요하다(읽기 전용 키)"
  case "$SRC" in *.manifest.json) ;; *) die "--key 는 .manifest.json 객체 키" ;; esac
  get() { # $1 = 키, $2 = 출력 파일 → HTTP 코드. 자격 증명은 stdin 설정으로만
    ak=$(printf '%s' "$ATOM_RESTORE_S3_ACCESS_KEY" | sed 's/[\\"]/\\&/g')
    sk=$(printf '%s' "$ATOM_RESTORE_S3_SECRET_KEY" | sed 's/[\\"]/\\&/g')
    c=$(printf 'user = "%s:%s"\n' "$ak" "$sk" \
      | "$CURL" -sS -o "$2" -w '%{http_code}' --max-time 7200 \
          --aws-sigv4 "aws:amz:${ATOM_RESTORE_S3_REGION:-us-east-1}:s3" -K - \
          "${ATOM_RESTORE_S3_ENDPOINT%/}/$ATOM_RESTORE_S3_BUCKET/$1" 2> "$TMP/curl.err") || true
    echo "${c:-000}" | cut -c1-3
  }
  c=$(get "$SRC" "$MANI"); [ "$c" = 200 ] || die "매니페스트 내려받기 실패(HTTP $c)"
fi
grep -q '"format": "atom-erp-pgdump-manifest/1"' "$MANI" || die "매니페스트 형식이 다르다"
M_SHA=$(mf sha256); M_SIZE=$(mf sizeBytes); M_PSHA=$(mf plainSha256); M_ENC=$(mf encryption)
M_FLY=$(mf flywayVersion); M_AUDIT=$(mf auditRows); M_KEY=$(mf objectKey); M_CREATED=$(mf createdAt)
info "덤프 시각 $M_CREATED · Flyway V$M_FLY · audit_log ${M_AUDIT}행 · 암호화 $M_ENC"
ENCF="$TMP/dump.enc"
if [ "$MODE" = local ]; then
  case "$M_ENC" in age) cp "$SRC.dump.age" "$ENCF" 2>/dev/null ;; *) cp "$SRC.dump.gpg" "$ENCF" 2>/dev/null ;; esac \
    || die "암호화 덤프 파일 없음($SRC.dump.$M_ENC)"
else
  c=$(get "$M_KEY" "$ENCF"); [ "$c" = 200 ] || die "덤프 내려받기 실패(HTTP $c)"
fi

# ---------------------------------------------------------------------
# 2) 무결성 · 복호화
# ---------------------------------------------------------------------
echo "-- 2) 무결성 · 복호화"
[ "$(fsize "$ENCF")" = "$M_SIZE" ] || die "암호화 덤프 크기가 매니페스트와 다르다"
[ "$(sha256 "$ENCF")" = "$M_SHA" ] || die "암호화 덤프 sha256 이 매니페스트와 다르다"
pass "암호화 덤프 크기 · sha256 = 매니페스트"
PLAIN="$TMP/dump.plain"
if [ "$M_ENC" = age ]; then
  [ -f "${ATOM_RESTORE_AGE_IDENTITY:-}" ] || die "ATOM_RESTORE_AGE_IDENTITY(age 개인키 파일)가 없다 — 오프라인 보관 키를 시험 동안만 둔다"
  "$AGE" -d -i "$ATOM_RESTORE_AGE_IDENTITY" -o "$PLAIN" "$ENCF" 2> "$TMP/dec.err" || die "복호화 실패: $(head -n 1 "$TMP/dec.err" | cut -c1-200)"
else
  [ -d "${ATOM_RESTORE_GPG_HOME:-}" ] || die "ATOM_RESTORE_GPG_HOME(개인키가 든 GNUPGHOME)이 없다"
  GNUPGHOME="$ATOM_RESTORE_GPG_HOME" "$GPG" --batch --yes --no-tty --quiet --output "$PLAIN" --decrypt "$ENCF" \
    2> "$TMP/dec.err" || die "복호화 실패: $(head -n 1 "$TMP/dec.err" | cut -c1-200)"
fi
rm -f "$ENCF"
[ "$(sha256 "$PLAIN")" = "$M_PSHA" ] || die "복호화한 덤프 sha256 이 매니페스트 plainSha256 과 다르다"
pass "평문 덤프 sha256 = 매니페스트"
"$PG_RESTORE" -l "$PLAIN" > "$TMP/toc" 2> "$TMP/pg_restore.err" || die "pg_restore -l 실패"

# ---------------------------------------------------------------------
# 4) 복원 · 확인
# ---------------------------------------------------------------------
echo "-- 4) 복원 → $T_DB"
if ! "$PG_RESTORE" -h "$T_HOST" -p "$T_PORT" -U "$T_USER" -d "$T_DB" -w --no-owner --no-privileges --exit-on-error \
     "$PLAIN" 2> "$TMP/pg_restore.err"; then
  die "pg_restore 실패: $(head -n 1 "$TMP/pg_restore.err" | cut -c1-200)"
fi
rm -f "$PLAIN"
pass "pg_restore 끝(--no-owner --no-privileges)"
META=$(q "SELECT current_setting('server_version') || '|' || coalesce((SELECT version FROM core.flyway_schema_history WHERE success AND version IS NOT NULL ORDER BY installed_rank DESC LIMIT 1), 'none') || '|' || (SELECT count(*) FROM core.audit_log)::text || '|' || coalesce(core.audit_verify_chain()::text, 'ok')") \
  || die "복원 DB 조회 실패: $(head -n 1 "$TMP/psql.err" | cut -c1-200)"
R_FLY=$(echo "$META" | cut -d'|' -f2); R_AUDIT=$(echo "$META" | cut -d'|' -f3); R_CHAIN=$(echo "$META" | cut -d'|' -f4)
[ "$R_FLY" = "$M_FLY" ] && pass "Flyway 최신 V$R_FLY = 매니페스트" || fail "Flyway 최신 V$R_FLY ≠ 매니페스트 V$M_FLY"
[ "$R_CHAIN" = ok ] && pass "감사 해시 체인 정상(core.audit_verify_chain() = NULL)" || fail "감사 해시 체인이 id $R_CHAIN 에서 끊겼다"
if [ "${R_AUDIT:-0}" -ge "${M_AUDIT:-0}" ] 2>/dev/null; then
  pass "audit_log ${R_AUDIT}행 ≥ 덤프 직전 ${M_AUDIT}행"
else
  fail "audit_log ${R_AUDIT}행 < 덤프 직전 ${M_AUDIT}행"
fi
REPORT_DIR="${ATOM_RESTORE_REPORT_DIR:-.}"
REPORT="$REPORT_DIR/restore-test-$(date -u +%Y%m%dT%H%M%SZ).txt"
COUNT_SQL="SELECT table_schema || '.' || table_name || '|' || (xpath('/row/c/text()', query_to_xml(format('SELECT count(*) AS c FROM %I.%I', table_schema, table_name), false, true, '')))[1]::text FROM information_schema.tables WHERE table_type = 'BASE TABLE' AND table_schema NOT IN ('pg_catalog','information_schema') ORDER BY 1"
if q "$COUNT_SQL" > "$TMP/counts"; then
  {
    echo "# atom-erp 복원 시험 보고 — 덤프 $M_KEY ($M_CREATED) → $T_DB"
    echo "# Flyway V$R_FLY · audit_log ${R_AUDIT}행 · 해시 체인 $R_CHAIN · 판정 FAIL $FAILS"
    echo "# 표|행 수"
    cat "$TMP/counts"
  } > "$REPORT"
  pass "표 $(wc -l < "$TMP/counts" | tr -d ' ')개 행 수 → $REPORT"
else
  fail "표별 행 수 조회 실패"
fi
if [ "$FAILS" -eq 0 ]; then
  echo "== RESTORE TEST PASS — 임시 DB $T_DB 는 결과 확인 뒤 사람이 DROP 한다 =="
  exit 0
fi
echo "== RESTORE TEST FAIL (FAIL $FAILS) =="
exit 1
