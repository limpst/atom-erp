#!/bin/sh
# Render 운영판 기동(render.prod.yaml · Dockerfile.prod): 기동 전 점검(preflight.sh) → 통과하면 run-erp.sh(prod 고정, CMN-04).
# 점검이 하나라도 FAIL 이면 서버를 띄우지 않는다(Render 는 배포 실패로 표시하고 이전 판을 유지).
set -eu
# Render 가 주는 포트로 듣는다(Spring SERVER_PORT)
export SERVER_PORT="${PORT:-8080}"
export ATOM_ERP_HOME=/opt/atom-erp
# Gotenberg private service 주소(host:port)를 URL 로
if [ -z "${GOTENBERG_URL:-}" ] && [ -n "${GOTENBERG_HOSTPORT:-}" ]; then
  export GOTENBERG_URL="http://${GOTENBERG_HOSTPORT}"
fi
/app/deploy/prod/preflight.sh
exec /app/deploy/prod/run-erp.sh
