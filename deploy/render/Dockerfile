# =====================================================================
# atom-erp Render 데모 이미지 (2026-11-29, 2026-12-03 CI 점검 반영) — Kotlin 서버 + Flutter web 한 컨테이너.
#  · 데이터: 내장 PostgreSQL 16(zonky) + 합성 시드(DevServer). 재시작마다 새로 만든다. 실제 회사 자료 없음.
#  · 인증: Caddy basic auth(DEMO_USER / DEMO_PASSWORD) 뒤에 local-noauth 서버. 운영(prod) 배포가 아니다.
#  · 운영 배포는 deploy/prod/run-erp.sh (Keycloak · S3 Object Lock · 외부 PostgreSQL) 를 쓴다.
# 빌드: Render 가 저장소 루트를 context 로 이 파일을 쓴다(render.yaml). 제외 목록 = Dockerfile.dockerignore(BuildKit).
# 검사: .github/workflows/ci.yml 의 docker job 이 push 없이 빌드하고 컨테이너를 띄워 /healthz 를 본다.
#
# 2026-12-03 고친 것(이 PC 에 docker 가 없어 한 번도 빌드되지 않았다):
#  1) ghcr.io/cirruslabs/flutter:3.50.1 태그가 없다(ghcr 최신 3.44.0) → 공식 Flutter 3.50.1 tarball(sha256 고정)을 받는다.
#  2) 실행 이미지에 libxml2 가 없다 → zonky postgres 바이너리가 libxml2.so.2 를 요구(readelf NEEDED). noble 로 고정하고 설치.
#  3) 베이스를 -noble 로 고정 — 새 Ubuntu 는 libxml2 soname 이 바뀔 수 있다.
#  4) Kotlin 컴파일러를 Gradle 안에서(in-process) — 별도 daemon 이 메모리 상한 밖으로 뜨지 않게.
# =====================================================================
ARG FLUTTER_VERSION=3.50.1
ARG FLUTTER_SHA256=4ad17fc8462fbcef2ba19ff4a78c0a16b7147fde1add8578e267ea62cdb92678

# 1) Flutter web
FROM debian:bookworm-slim AS web
ARG FLUTTER_VERSION
ARG FLUTTER_SHA256
RUN apt-get update \
 && apt-get install -y --no-install-recommends ca-certificates curl git unzip xz-utils \
 && rm -rf /var/lib/apt/lists/*
RUN useradd -m -u 10002 build && mkdir -p /opt /src && chown build /opt /src
USER build
RUN curl -fsSL -o /tmp/flutter.tar.xz \
      "https://storage.googleapis.com/flutter_infra_release/releases/stable/linux/flutter_linux_${FLUTTER_VERSION}-stable.tar.xz" \
 && echo "${FLUTTER_SHA256}  /tmp/flutter.tar.xz" | sha256sum -c - \
 && tar -xJf /tmp/flutter.tar.xz -C /opt && rm /tmp/flutter.tar.xz
ENV PATH=/opt/flutter/bin:$PATH PUB_CACHE=/home/build/.pub-cache
RUN flutter config --no-analytics >/dev/null && flutter --version
WORKDIR /src/apps/erp_flutter
COPY --chown=build apps/erp_flutter/ ./
RUN flutter pub get --enforce-lockfile && flutter build web --release

# 2) Kotlin 서버 — DevServer(시험 소스셋) 실행에 필요한 클래스패스를 /src/apps/erp-server/build/demo 로 모은다
FROM eclipse-temurin:21-jdk-noble AS server
WORKDIR /src
COPY . ./
RUN ./gradlew --no-daemon --max-workers=2 -Dorg.gradle.jvmargs="-Xmx2g" \
      -Pkotlin.compiler.execution.strategy=in-process \
      --init-script deploy/render/demo-dist.init.gradle.kts :apps:erp-server:demoDist --console=plain

# 3) 실행 이미지
FROM caddy:2 AS caddy
FROM eclipse-temurin:21-jre-noble
# 내장 PostgreSQL(zonky) 바이너리는 libxml2.so.2 · libz.so.1 을 시스템에서 찾는다(나머지 icu · ssl 은 같이 들어 있음)
RUN apt-get update \
 && apt-get install -y --no-install-recommends libxml2 zlib1g \
 && rm -rf /var/lib/apt/lists/*
RUN useradd -m -u 10001 app && mkdir -p /app && chown app /app
COPY --from=caddy /usr/bin/caddy /usr/bin/caddy
COPY --from=server --chown=app /src/apps/erp-server/build/demo/ /app/
COPY --from=web --chown=app /src/apps/erp_flutter/build/web/ /app/web/
COPY --chown=app deploy/render/Caddyfile deploy/render/start.sh /app/
RUN chmod +x /app/start.sh
# 내장 PostgreSQL 은 root 로 돌 수 없다(initdb 거부) — 여기서부터 app 사용자. 압축 해제 위치 = java.io.tmpdir(/tmp)
USER app
WORKDIR /app
ENV ATOM_DEV_PORT=8081 JAVA_OPTS="-Xmx1g -XX:+UseSerialGC"
CMD ["/app/start.sh"]
