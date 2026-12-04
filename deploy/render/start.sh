#!/bin/sh
# Render 데모 기동: Kotlin 서버(DevServer · 내장 PostgreSQL · 합성 시드)를 뒤에, Caddy(basic auth)를 앞에 둔다.
set -eu
: "${DEMO_USER:?DEMO_USER 가 비었습니다(Render 환경변수)}"
: "${DEMO_PASSWORD:?DEMO_PASSWORD 가 비었습니다(Render 환경변수, sync:false)}"
if [ "${#DEMO_PASSWORD}" -lt 12 ]; then echo "DEMO_PASSWORD 는 12자 이상" >&2; exit 64; fi
DEMO_PASSWORD_HASH=$(caddy hash-password --plaintext "$DEMO_PASSWORD")
export DEMO_PASSWORD_HASH
unset DEMO_PASSWORD
cd /app
# shellcheck disable=SC2086
java $JAVA_OPTS -Dfile.encoding=UTF-8 -cp "$(cat classpath.txt)" com.atomeng.devserver.DevServer &
exec caddy run --config /app/Caddyfile --adapter caddyfile
