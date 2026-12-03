#!/usr/bin/env sh
# =====================================================================
# atom-erp 운영 DB 월 1회 덤프 → 암호화 → S3 Object Lock(COMPLIANCE, 5년) 보관 (체크리스트 A-8 ②)
#  왜: Render Postgres PITR 은 7일뿐이다. 법정 보존(5년)을 위해 월 1회 논리 덤프를 지울 수 없는 저장소에 둔다.
#  흐름:
#   1) 환경 점검 — 필수값 · 보존 기간 ≥ 1826일 · 암호화 수신자는 **공개키만**(개인키 모양이면 FAIL) · https 저장소
#   2) 저장소 점검 — 버킷 Object Lock Enabled(아니면 업로드하지 않고 FAIL)
#   3) DB 정보 — server_version · Flyway 최신 버전 · core.audit_log 행 수 · 해시 체인 core.audit_verify_chain()
#   4) pg_dump -Fc -Z 6(custom 형식 · 압축) → pg_restore -l 로 읽히는지 확인 → 평문 sha256 기록
#   5) 암호화(age 기본, gpg 선택) → 평문 덤프 즉시 삭제
#   6) 업로드 — 덤프 · 매니페스트 둘 다 x-amz-object-lock-mode: COMPLIANCE + retain-until(지금 + 보존 일수)
#      + Content-MD5 + If-None-Match: *(덮어쓰기 금지) → HEAD 로 COMPLIANCE 확인
#   7) 매니페스트(JSON, 비밀값 없음)를 출력한다. 오래된 덤프 정리는 하지 않는다 — Object Lock 이 보존 기간 동안 지키고,
#      기간이 끝난 뒤 지우기는 사람이 결정한다(버킷 수명 주기 규칙은 사람이 따로 켠다).
#  비밀값: DB 비밀번호는 PGPASSWORD 환경변수로만, S3 키는 curl 설정 stdin(-K -) 또는 aws 의 환경변수로만 넘긴다.
#          명령줄 · 출력 · 매니페스트에 나오지 않는다(시험: apps/erp-server ProdDbBackupScriptTest).
#
# 사용:
#   ATOM_ENV_FILE=/etc/atom-erp/backup.env deploy/prod/backup/pg-dump-monthly.sh            실제 실행
#   deploy/prod/backup/pg-dump-monthly.sh --dry-run                                          환경 · 도구 · 버킷 점검만
# 환경변수: deploy/prod/backup/backup.env.example. 절차 · 복원 시험: deploy/prod/backup/README.md
# 대역(시험): ATOM_BACKUP_PG_DUMP · _PG_RESTORE · _PSQL · _AGE · _GPG · _CURL · _AWS 로 실행 파일을 바꾼다.
#            ATOM_BACKUP_NOW(유닉스 초)로 시각을 고정한다.
# 종료 코드: 0 성공 · 1 실패 · 64 인자 오류
# =====================================================================
set -u

DRY=0
for a in "$@"; do
  case "$a" in
    --dry-run) DRY=1 ;;
    -h|--help) sed -n '2,30p' "$0"; exit 0 ;;
    *) echo "pg-dump-monthly.sh: 모르는 인자: $a (--dry-run 만 받는다)" >&2; exit 64 ;;
  esac
done

ENV_FILE="${ATOM_ENV_FILE:-/etc/atom-erp/backup.env}"
if [ -f "$ENV_FILE" ]; then
  set -a
  # shellcheck disable=SC1090
  . "$ENV_FILE"
  set +a
  ENV_NOTE="환경 파일 읽음: $ENV_FILE"
else
  ENV_NOTE="환경 파일 없음($ENV_FILE) — 플랫폼 환경변수만 본다"
fi

PG_DUMP="${ATOM_BACKUP_PG_DUMP:-pg_dump}"
PG_RESTORE="${ATOM_BACKUP_PG_RESTORE:-pg_restore}"
PSQL="${ATOM_BACKUP_PSQL:-psql}"
AGE="${ATOM_BACKUP_AGE:-age}"
GPG="${ATOM_BACKUP_GPG:-gpg}"
CURL="${ATOM_BACKUP_CURL:-curl}"
AWS="${ATOM_BACKUP_AWS:-aws}"

umask 077
TMP=$(mktemp -d "${TMPDIR:-/tmp}/atom-pgdump.XXXXXX") || { echo "mktemp 실패" >&2; exit 1; }
trap 'rm -rf "$TMP"' EXIT INT TERM

FAILS=0
pass() { echo "[PASS] $*"; }
fail() { echo "[FAIL] $*"; FAILS=$((FAILS + 1)); }
warn() { echo "[WARN] $*"; }
info() { echo "[INFO] $*"; }
die() { fail "$*"; echo "== 백업 실패 (FAIL $FAILS) =="; exit 1; }

# 값 출력 없이 JSON 문자열로 쓸 수 있게(따옴표 · 역슬래시 · 줄바꿈 제거)
jstr() { printf '%s' "$1" | tr -d '"\\\n\r'; }
sha256() { if command -v sha256sum >/dev/null 2>&1; then sha256sum "$1" | cut -d' ' -f1; else shasum -a 256 "$1" | cut -d' ' -f1; fi; }
fsize() { wc -c < "$1" | tr -d ' '; }
# MD5 → base64 (Content-MD5). openssl 이 없으면 md5sum 16진 → 8진 printf → base64
md5b64() {
  if command -v openssl >/dev/null 2>&1; then
    openssl dgst -md5 -binary "$1" | base64
  else
    hex=$(md5sum "$1" | cut -d' ' -f1)
    out=""
    while [ -n "$hex" ]; do
      b=$(printf '%s' "$hex" | cut -c1-2); hex=$(printf '%s' "$hex" | cut -c3-)
      out="$out\\$(printf '%03o' "0x$b")"
    done
    # shellcheck disable=SC2059
    printf "$out" | base64
  fi
}
# 유닉스 초 → UTC 문자열(GNU date -d @ · BSD date -r)
fmt_epoch() { date -u -d "@$1" "+$2" 2>/dev/null || date -u -r "$1" "+$2"; }

echo "== atom-erp DB 덤프 보관 ($(date -u +%Y-%m-%dT%H:%M:%SZ)) =="
info "$ENV_NOTE"

# ---------------------------------------------------------------------
# 1) 환경
# ---------------------------------------------------------------------
echo "-- 1) 환경"
S3_ENDPOINT="${ATOM_BACKUP_S3_ENDPOINT:-${ATOM_EVIDENCE_S3_ENDPOINT:-}}"
S3_REGION="${ATOM_BACKUP_S3_REGION:-${ATOM_EVIDENCE_S3_REGION:-us-east-1}}"
S3_BUCKET="${ATOM_BACKUP_S3_BUCKET:-}"
S3_PREFIX="${ATOM_BACKUP_S3_PREFIX:-pg-dump/}"
DB_USER="${ATOM_BACKUP_PG_USER:-${PG_APP_USER:-}}"
DB_PASS="${ATOM_BACKUP_PG_PASSWORD:-${PG_APP_PASSWORD:-}}"
RETENTION_DAYS="${ATOM_BACKUP_RETENTION_DAYS:-1830}"
ENC="${ATOM_BACKUP_ENCRYPT:-age}"
UPLOADER="${ATOM_BACKUP_UPLOADER:-curl}"

for v in PG_HOST PG_DB; do
  eval "val=\${$v:-}"
  if [ -z "$val" ]; then fail "$v 가 비어 있다"; else pass "$v 있음"; fi
done
[ -n "$DB_USER" ] && pass "DB 사용자 있음" || fail "ATOM_BACKUP_PG_USER(또는 PG_APP_USER)가 비어 있다"
[ -n "$DB_PASS" ] && pass "DB 비밀번호 있음" || fail "ATOM_BACKUP_PG_PASSWORD(또는 PG_APP_PASSWORD)가 비어 있다"
[ -n "$S3_BUCKET" ] && pass "보관 버킷 $S3_BUCKET" || fail "ATOM_BACKUP_S3_BUCKET 이 비어 있다(Object Lock 을 켜고 만든 별도 버킷)"
[ -n "${ATOM_BACKUP_S3_ACCESS_KEY:-}" ] && [ -n "${ATOM_BACKUP_S3_SECRET_KEY:-}" ] && pass "보관용 S3 키 있음" \
  || fail "ATOM_BACKUP_S3_ACCESS_KEY · ATOM_BACKUP_S3_SECRET_KEY 가 비어 있다(쓰기 전용 키 — 지우기 권한 없음)"
case "$S3_ENDPOINT" in
  https://*) pass "S3 주소 https" ;;
  '') fail "ATOM_BACKUP_S3_ENDPOINT(또는 ATOM_EVIDENCE_S3_ENDPOINT)가 비어 있다" ;;
  *) fail "S3 주소는 https:// 여야 한다" ;;
esac
case "$RETENTION_DAYS" in
  ''|*[!0-9]*) fail "ATOM_BACKUP_RETENTION_DAYS 가 숫자가 아니다" ;;
  *) if [ "$RETENTION_DAYS" -lt 1826 ]; then fail "ATOM_BACKUP_RETENTION_DAYS=$RETENTION_DAYS — 5년(1826일) 미만"
     else pass "보존 ${RETENTION_DAYS}일(COMPLIANCE)"; fi ;;
esac
case "$S3_PREFIX" in
  */) ;;
  *) S3_PREFIX="$S3_PREFIX/" ;;
esac
case "$S3_PREFIX" in
  /*|*..*) fail "ATOM_BACKUP_S3_PREFIX 는 / 로 시작하거나 .. 를 담을 수 없다" ;;
esac

# 암호화 수신자 — 공개키만. 개인키 모양이면 FAIL(개인키는 서버에 두지 않는다)
looks_private() { printf '%s' "$1" | grep -Eq 'AGE-SECRET-KEY-|PRIVATE KEY'; }
case "$ENC" in
  age)
    if [ -n "${ATOM_BACKUP_AGE_RECIPIENTS_FILE:-}" ]; then
      if [ ! -f "$ATOM_BACKUP_AGE_RECIPIENTS_FILE" ]; then fail "ATOM_BACKUP_AGE_RECIPIENTS_FILE 이 없다"
      elif grep -Eq 'AGE-SECRET-KEY-|PRIVATE KEY' "$ATOM_BACKUP_AGE_RECIPIENTS_FILE"; then
        fail "age 수신자 파일에 개인키가 있다 — 서버에는 공개키(age1…)만 둔다"
      else pass "age 수신자 파일(공개키)"; fi
    elif [ -n "${ATOM_BACKUP_AGE_RECIPIENTS:-}" ]; then
      if looks_private "$ATOM_BACKUP_AGE_RECIPIENTS"; then fail "ATOM_BACKUP_AGE_RECIPIENTS 가 개인키다 — 공개키(age1…)만 둔다"
      else
        bad=0
        for r in $ATOM_BACKUP_AGE_RECIPIENTS; do case "$r" in age1*) ;; *) bad=1 ;; esac; done
        if [ "$bad" = 1 ]; then fail "ATOM_BACKUP_AGE_RECIPIENTS 는 age1… 공개키(공백 구분)만"; else pass "age 수신자(공개키)"; fi
      fi
    else
      fail "ATOM_BACKUP_AGE_RECIPIENTS(또는 _FILE)가 비어 있다 — 암호화 없이 올리지 않는다"
    fi ;;
  gpg)
    if [ -z "${ATOM_BACKUP_GPG_RECIPIENT_FILE:-}" ] || [ ! -f "${ATOM_BACKUP_GPG_RECIPIENT_FILE:-}" ]; then
      fail "ATOM_BACKUP_GPG_RECIPIENT_FILE(공개키 파일)이 없다"
    elif grep -q 'PRIVATE KEY' "$ATOM_BACKUP_GPG_RECIPIENT_FILE"; then
      fail "gpg 수신자 파일에 개인키가 있다 — 공개키만 둔다"
    else pass "gpg 수신자 파일(공개키)"; fi ;;
  *) fail "ATOM_BACKUP_ENCRYPT=$ENC — age 또는 gpg 만" ;;
esac
case "$UPLOADER" in
  curl|aws) pass "업로드 도구 $UPLOADER" ;;
  *) fail "ATOM_BACKUP_UPLOADER=$UPLOADER — curl 또는 aws 만" ;;
esac
[ "$FAILS" -eq 0 ] || die "환경 점검 실패 — 덤프 · 업로드하지 않았다"

# ---------------------------------------------------------------------
# S3 도우미 — 자격 증명은 stdin 설정(curl) 또는 이 명령에만 붙는 환경변수(aws)로만
# ---------------------------------------------------------------------
BASE="${S3_ENDPOINT%/}/$S3_BUCKET"
curl_s3() { # $1 = 본문 출력 파일, 나머지 = curl 인자 → HTTP 코드
  o="$1"; shift
  ak=$(printf '%s' "$ATOM_BACKUP_S3_ACCESS_KEY" | sed 's/[\\"]/\\&/g')
  sk=$(printf '%s' "$ATOM_BACKUP_S3_SECRET_KEY" | sed 's/[\\"]/\\&/g')
  c=$(printf 'user = "%s:%s"\n' "$ak" "$sk" \
    | "$CURL" -sS -o "$o" -w '%{http_code}' --aws-sigv4 "aws:amz:$S3_REGION:s3" -K - "$@" 2> "$TMP/curl.err") || true
  echo "${c:-000}" | cut -c1-3
}
aws_s3() { # aws s3api … (자격 증명은 환경변수로만)
  AWS_ACCESS_KEY_ID="$ATOM_BACKUP_S3_ACCESS_KEY" AWS_SECRET_ACCESS_KEY="$ATOM_BACKUP_S3_SECRET_KEY" \
    AWS_DEFAULT_REGION="$S3_REGION" "$AWS" --endpoint-url "${S3_ENDPOINT%/}" s3api "$@" 2> "$TMP/aws.err"
}

# ---------------------------------------------------------------------
# 2) 버킷 Object Lock
# ---------------------------------------------------------------------
echo "-- 2) 버킷 Object Lock"
if [ "$UPLOADER" = aws ]; then
  aws_s3 get-object-lock-configuration --bucket "$S3_BUCKET" > "$TMP/lock" || : > "$TMP/lock"
  code=200; [ -s "$TMP/lock" ] || code=000
else
  code=$(curl_s3 "$TMP/lock" --max-time 30 "$BASE?object-lock")
fi
if [ "$code" != 200 ]; then
  die "버킷 $S3_BUCKET Object Lock 설정 조회 실패(HTTP $code) — 업로드하지 않았다"
elif grep -Eq '<ObjectLockEnabled>Enabled</ObjectLockEnabled>|"ObjectLockEnabled": *"Enabled"' "$TMP/lock"; then
  pass "버킷 $S3_BUCKET Object Lock Enabled"
  if grep -Eq 'GOVERNANCE' "$TMP/lock"; then
    warn "버킷 기본 보존 모드가 GOVERNANCE 다 — 객체마다 COMPLIANCE 를 명시해 올린다. 버킷 기본값도 COMPLIANCE 로 바꾼다"
  fi
else
  die "버킷 $S3_BUCKET Object Lock 꺼짐 — 지울 수 있는 버킷에는 올리지 않는다"
fi

# ---------------------------------------------------------------------
# 3) DB 정보 · 해시 체인
# ---------------------------------------------------------------------
echo "-- 3) DB 정보"
export PGPASSWORD="$DB_PASS"
export PGCONNECT_TIMEOUT="${PGCONNECT_TIMEOUT:-15}"
PGPORT_V="${PG_PORT:-5432}"
META_SQL="SELECT current_setting('server_version') || '|' || coalesce((SELECT version FROM core.flyway_schema_history WHERE success AND version IS NOT NULL ORDER BY installed_rank DESC LIMIT 1), 'none') || '|' || (SELECT count(*) FROM core.audit_log)::text || '|' || coalesce(core.audit_verify_chain()::text, 'ok')"
if ! "$PSQL" -h "$PG_HOST" -p "$PGPORT_V" -U "$DB_USER" -d "$PG_DB" -w -X -At -v ON_ERROR_STOP=1 -c "$META_SQL" \
     > "$TMP/meta" 2> "$TMP/psql.err"; then
  die "DB 정보 조회 실패: $(head -n 1 "$TMP/psql.err" | cut -c1-200)"
fi
IFS='|' read -r SERVER_VERSION FLYWAY_VERSION AUDIT_ROWS AUDIT_CHAIN < "$TMP/meta"
pass "server_version $SERVER_VERSION · Flyway 최신 V$FLYWAY_VERSION · audit_log ${AUDIT_ROWS}행"
if [ "$AUDIT_CHAIN" = ok ]; then
  pass "감사 해시 체인 정상(core.audit_verify_chain() = NULL)"
else
  warn "감사 해시 체인이 id $AUDIT_CHAIN 에서 끊겼다 — 덤프는 그대로 보관하고 매니페스트에 적는다. 즉시 사람이 조사한다"
fi

NOW="${ATOM_BACKUP_NOW:-$(date -u +%s)}"
STAMP=$(fmt_epoch "$NOW" '%Y%m%dT%H%M%SZ')
CREATED=$(fmt_epoch "$NOW" '%Y-%m-%dT%H:%M:%SZ')
UNTIL=$(fmt_epoch $((NOW + RETENTION_DAYS * 86400)) '%Y-%m-%dT%H:%M:%SZ')
YM=$(fmt_epoch "$NOW" '%Y/%m')
case "$ENC" in age) EXT=age ;; *) EXT=gpg ;; esac
NAME="$PG_DB-$STAMP"
KEY_DUMP="$S3_PREFIX$PG_DB/$YM/$NAME.dump.$EXT"
KEY_MANIFEST="$S3_PREFIX$PG_DB/$YM/$NAME.manifest.json"
info "보관 위치 s3://$S3_BUCKET/$KEY_DUMP (보존 끝 $UNTIL)"

if [ "$DRY" = 1 ]; then
  echo "== 드라이런 통과 — 덤프 · 업로드하지 않았다 =="
  exit 0
fi

# ---------------------------------------------------------------------
# 4) pg_dump
# ---------------------------------------------------------------------
echo "-- 4) pg_dump"
PLAIN="$TMP/$NAME.dump"
if ! "$PG_DUMP" -h "$PG_HOST" -p "$PGPORT_V" -U "$DB_USER" -d "$PG_DB" -w -Fc -Z 6 --no-password -f "$PLAIN" \
     2> "$TMP/pg_dump.err"; then
  die "pg_dump 실패: $(head -n 1 "$TMP/pg_dump.err" | cut -c1-200)"
fi
PG_DUMP_VERSION=$("$PG_DUMP" --version 2>/dev/null | head -n 1)
if ! "$PG_RESTORE" -l "$PLAIN" > "$TMP/toc" 2> "$TMP/pg_restore.err"; then
  die "덤프를 pg_restore -l 로 읽지 못했다: $(head -n 1 "$TMP/pg_restore.err" | cut -c1-200)"
fi
TOC_ENTRIES=$(grep -vc '^;' "$TMP/toc" | tr -d ' ')
PLAIN_SHA=$(sha256 "$PLAIN")
PLAIN_SIZE=$(fsize "$PLAIN")
pass "덤프 ${PLAIN_SIZE}바이트 · 목차 ${TOC_ENTRIES}개 · sha256 ${PLAIN_SHA}"

# ---------------------------------------------------------------------
# 5) 암호화
# ---------------------------------------------------------------------
echo "-- 5) 암호화($ENC)"
ENCF="$TMP/$NAME.dump.$EXT"
if [ "$ENC" = age ]; then
  if [ -n "${ATOM_BACKUP_AGE_RECIPIENTS_FILE:-}" ]; then
    set -- -R "$ATOM_BACKUP_AGE_RECIPIENTS_FILE"
    RECIPIENT_NOTE="age 수신자 파일"
  else
    set --
    for r in $ATOM_BACKUP_AGE_RECIPIENTS; do set -- "$@" -r "$r"; done
    RECIPIENT_NOTE="$ATOM_BACKUP_AGE_RECIPIENTS"
  fi
  "$AGE" -e "$@" -o "$ENCF" "$PLAIN" 2> "$TMP/enc.err"
  rc=$?
else
  mkdir -p "$TMP/gnupg"
  GNUPGHOME="$TMP/gnupg" "$GPG" --batch --yes --no-tty --quiet --trust-model always \
    --recipient-file "$ATOM_BACKUP_GPG_RECIPIENT_FILE" --output "$ENCF" --encrypt "$PLAIN" 2> "$TMP/enc.err"
  rc=$?
  RECIPIENT_NOTE="gpg 수신자 파일 $(basename "$ATOM_BACKUP_GPG_RECIPIENT_FILE")"
fi
rm -f "$PLAIN"
if [ "$rc" -ne 0 ] || [ ! -s "$ENCF" ]; then
  die "암호화 실패: $(head -n 1 "$TMP/enc.err" | cut -c1-200)"
fi
ENC_SHA=$(sha256 "$ENCF")
ENC_SIZE=$(fsize "$ENCF")
pass "암호화 ${ENC_SIZE}바이트 · sha256 ${ENC_SHA} · 평문 덤프 삭제"

# ---------------------------------------------------------------------
# 6) 매니페스트 · 업로드
# ---------------------------------------------------------------------
MANI="$TMP/$NAME.manifest.json"
{
  echo "{"
  echo "  \"format\": \"atom-erp-pgdump-manifest/1\","
  echo "  \"createdAt\": \"$CREATED\","
  echo "  \"database\": \"$(jstr "$PG_DB")\","
  echo "  \"serverVersion\": \"$(jstr "$SERVER_VERSION")\","
  echo "  \"pgDumpVersion\": \"$(jstr "$PG_DUMP_VERSION")\","
  echo "  \"flywayVersion\": \"$(jstr "$FLYWAY_VERSION")\","
  echo "  \"auditRows\": $(jstr "$AUDIT_ROWS"),"
  echo "  \"auditChain\": \"$(jstr "$AUDIT_CHAIN")\","
  echo "  \"dumpFormat\": \"custom -Z 6\","
  echo "  \"tocEntries\": $TOC_ENTRIES,"
  echo "  \"plainSha256\": \"$PLAIN_SHA\","
  echo "  \"plainSizeBytes\": $PLAIN_SIZE,"
  echo "  \"encryption\": \"$ENC\","
  echo "  \"recipients\": \"$(jstr "$RECIPIENT_NOTE")\","
  echo "  \"bucket\": \"$(jstr "$S3_BUCKET")\","
  echo "  \"objectKey\": \"$(jstr "$KEY_DUMP")\","
  echo "  \"sha256\": \"$ENC_SHA\","
  echo "  \"sizeBytes\": $ENC_SIZE,"
  echo "  \"lockMode\": \"COMPLIANCE\","
  echo "  \"retainUntil\": \"$UNTIL\""
  echo "}"
} > "$MANI"

echo "-- 6) 업로드(COMPLIANCE, $UNTIL 까지)"
put_locked() { # $1 = 파일, $2 = 키, $3 = Content-Type
  md5=$(md5b64 "$1")
  if [ "$UPLOADER" = aws ]; then
    if aws_s3 put-object --bucket "$S3_BUCKET" --key "$2" --body "$1" --content-type "$3" --content-md5 "$md5" \
         --object-lock-mode COMPLIANCE --object-lock-retain-until-date "$UNTIL" --if-none-match '*' > "$TMP/put.out"; then
      echo 200
    else
      echo "aws:$(head -n 1 "$TMP/aws.err" | cut -c1-120)"
    fi
  else
    curl_s3 "$TMP/put.out" --max-time "${ATOM_BACKUP_UPLOAD_TIMEOUT_SEC:-7200}" -T "$1" \
      -H "Content-Type: $3" -H "Content-MD5: $md5" -H "If-None-Match: *" \
      -H "x-amz-object-lock-mode: COMPLIANCE" -H "x-amz-object-lock-retain-until-date: $UNTIL" "$BASE/$2"
  fi
}
head_mode() { # $1 = 키 → 보존 모드(없으면 빈 값)
  if [ "$UPLOADER" = aws ]; then
    aws_s3 head-object --bucket "$S3_BUCKET" --key "$1" 2>/dev/null | sed -n 's/.*"ObjectLockMode": *"\([A-Z]*\)".*/\1/p' | head -n 1
  else
    c=$(curl_s3 /dev/null --max-time 30 -I -D "$TMP/head.h" "$BASE/$1")
    [ "$c" = 200 ] && tr -d '\r' < "$TMP/head.h" | sed -n 's/^[Xx]-[Aa]mz-[Oo]bject-[Ll]ock-[Mm]ode: *\([A-Z]*\).*/\1/p' | head -n 1
  fi
}
for pair in "$ENCF|$KEY_DUMP|application/octet-stream" "$MANI|$KEY_MANIFEST|application/json"; do
  f=${pair%%|*}; rest=${pair#*|}; k=${rest%%|*}; ct=${rest#*|}
  code=$(put_locked "$f" "$k" "$ct")
  case "$code" in
    200) ;;
    412) die "s3://$S3_BUCKET/$k 이 이미 있다(덮어쓰기 금지, HTTP 412)" ;;
    *) die "업로드 실패 s3://$S3_BUCKET/$k (HTTP $code)" ;;
  esac
  mode=$(head_mode "$k")
  if [ "$mode" = COMPLIANCE ]; then
    pass "올림 s3://$S3_BUCKET/$k · 보존 모드 COMPLIANCE 확인"
  else
    die "올렸지만 보존 모드가 COMPLIANCE 가 아니다(${mode:-없음}): s3://$S3_BUCKET/$k — 버킷 설정을 사람이 확인"
  fi
done

echo "-- 7) 매니페스트"
cat "$MANI"
echo "== BACKUP OK s3://$S3_BUCKET/$KEY_DUMP (FAIL 0) =="
exit 0
