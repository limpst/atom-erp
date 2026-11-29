# =====================================================================
# atom-erp Render 데모 이미지 (2026-11-29) — Kotlin 서버 + Flutter web 한 컨테이너.
#  · 데이터: 내장 PostgreSQL 16(zonky) + 합성 시드(DevServer). 재시작마다 새로 만든다. 실제 회사 자료 없음.
#  · 인증: Caddy basic auth(DEMO_USER / DEMO_PASSWORD) 뒤에 local-noauth 서버. 운영(prod) 배포가 아니다.
#  · 운영 배포는 deploy/prod/run-erp.sh (Keycloak · S3 Object Lock · 외부 PostgreSQL) 를 쓴다.
# 빌드: Render 가 저장소 루트를 context 로 이 파일을 쓴다(render.yaml).
# =====================================================================
ARG FLUTTER_VERSION=3.50.1

# 1) Flutter web
FROM ghcr.io/cirruslabs/flutter:${FLUTTER_VERSION} AS web
WORKDIR /src/apps/erp_flutter
COPY apps/erp_flutter/ ./
RUN flutter pub get && flutter build web --release

# 2) Kotlin 서버 — DevServer(시험 소스셋) 실행에 필요한 클래스패스를 /src/apps/erp-server/build/demo 로 모은다
FROM eclipse-temurin:21-jdk AS server
WORKDIR /src
COPY . ./
RUN ./gradlew --no-daemon --max-workers=2 -Dorg.gradle.jvmargs="-Xmx2g" \
      --init-script deploy/render/demo-dist.init.gradle.kts :apps:erp-server:demoDist --console=plain

# 3) 실행 이미지
FROM caddy:2 AS caddy
FROM eclipse-temurin:21-jre
RUN useradd -m -u 10001 app && mkdir -p /app && chown app /app
COPY --from=caddy /usr/bin/caddy /usr/bin/caddy
COPY --from=server --chown=app /src/apps/erp-server/build/demo/ /app/
COPY --from=web --chown=app /src/apps/erp_flutter/build/web/ /app/web/
COPY --chown=app deploy/render/Caddyfile deploy/render/start.sh /app/
RUN chmod +x /app/start.sh
# 내장 PostgreSQL 은 root 로 돌 수 없다
USER app
WORKDIR /app
ENV ATOM_DEV_PORT=8081 JAVA_OPTS="-Xmx1g -XX:+UseSerialGC"
CMD ["/app/start.sh"]
