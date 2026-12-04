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
# 2026-12-04 고친 것(묶음 Y1): CI run 47304813676 1차 시도가 Maven Central 429(kotlin-gradle-plugins-bom:2.4.21 POM)로 실패.
#  원인 = `COPY . ./` 뒤 Gradle 층이 소스가 바뀔 때마다 다시 돌아 의존성 전부(로컬 측정: modules-2 파일 679개 · wrapper 포함 577 MB)를 매번 다시 받았다.
#  → 2a 빌드 파일만 · 2b 의존성 층(재시도 속성 · RUN 안 재시도 · cache mount) · 2c 소스 빌드로 나눴다.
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

# 2a) Gradle 빌드 파일만 추린다(묶음 Y1, 2026-12-04 CI 429 대응).
#  build context 를 bind mount 로 읽어 *.gradle.kts · gradle.properties · gradle/ · gradlew 만 /out 에 복사한다(층에 context 를 남기지 않음).
#  이 RUN 은 context 가 바뀔 때마다 다시 돌지만 결과(/out)가 같으면 다음 단계의 COPY --from 은 캐시가 맞는다(BuildKit 은 내용으로 비교).
FROM eclipse-temurin:21-jdk-noble AS gradle-files
RUN --mount=type=bind,target=/ctx \
    mkdir -p /out && cd /ctx \
 && cp --parents gradlew /out/ && cp -r --parents gradle /out/ \
 && find . \( -path ./apps/erp_flutter -o -path ./apps/erp-web -o -name build -o -name node_modules -o -name .gradle \) -prune \
         -o \( -name '*.gradle.kts' -o -name gradle.properties \) -print | xargs -I{} cp --parents {} /out/

# 2b) 외부 의존성 층 — 빌드 파일이 같으면 캐시(gha · Render 층 캐시)에서 그대로 나오고 Maven Central 을 부르지 않는다.
#  · Gradle 재시도(9.7.1 ErrorHandlingModuleComponentRepository · NetworkingIssueVerifier, javap 확인): 408 · 429 · 5xx · 소켓 오류를
#    "일시 오류"로 보고 같은 파일을 다시 받는다. 기본 = 3번 시도 · 첫 대기 1000 ms(2배씩). 다 실패하면 그 저장소를 빌드 끝까지 끈다.
#    → 6번 · 첫 대기 5 s(5+10+20+40+80 = 최대 155 s)로 늘린다. 내부 속성이라 Gradle 판이 바뀌면 다시 확인한다.
#  · 그래도 실패하면 RUN 안에서 2번 더(60 s · 120 s 뒤). 이 단계는 받기만 하므로 다시 돌려도 안전하다.
#  · cache mount(/gradle-cache = 받는 동안의 GRADLE_USER_HOME): 같은 빌더에서는 빌드 파일이 바뀌어도 이미 받은 파일을 다시 쓴다.
#    gha 캐시는 cache mount 를 저장하지 않고, Render 가 cache mount 를 빌드 사이에 남기는지는 문서에 없다(2026-12-04 확인)
#    → mount 가 비어 있어도 그대로 동작한다(전부 새로 받음). 층에는 modules-2 · wrapper 만 복사해 둔다.
FROM eclipse-temurin:21-jdk-noble AS gradle-deps
WORKDIR /src
COPY --from=gradle-files /out/ ./
ENV GRADLE_USER_HOME=/gradle-home \
    GRADLE_RETRY_OPTS="-Dorg.gradle.internal.repository.max.tentatives=6 -Dorg.gradle.internal.repository.initial.backoff=5000"
RUN --mount=type=cache,id=atom-erp-gradle-home,target=/gradle-cache,sharing=locked \
    ok=0; for n in 1 2 3; do \
      if GRADLE_USER_HOME=/gradle-cache ./gradlew --no-daemon --max-workers=2 -Dorg.gradle.jvmargs="-Xmx2g" $GRADLE_RETRY_OPTS \
           --init-script deploy/render/resolve-deps.init.gradle.kts resolveDependencies --console=plain; then ok=1; break; fi; \
      [ "$n" = 3 ] || { echo "[gradle-deps] 의존성 받기 실패 $n/3 — $((n * 60)) s 뒤 다시(Maven Central 429 등)" >&2; sleep $((n * 60)); }; \
    done; [ "$ok" = 1 ] \
 && mkdir -p "$GRADLE_USER_HOME/caches" "$GRADLE_USER_HOME/wrapper" \
 && cp -a /gradle-cache/caches/modules-2 "$GRADLE_USER_HOME/caches/" \
 && cp -a /gradle-cache/wrapper/dists "$GRADLE_USER_HOME/wrapper/" \
 && find "$GRADLE_USER_HOME/caches" -name '*.lock' -type f -delete \
 && find "$GRADLE_USER_HOME/wrapper" -name '*.zip' -type f -delete

# 2c) Kotlin 서버 — DevServer(시험 소스셋) 실행에 필요한 클래스패스를 /src/apps/erp-server/build/demo 로 모은다
#  의존성은 2b 층에 있다(로컬 시험: 빌드 파일만으로 받은 GRADLE_USER_HOME 에서 --offline 으로 demoDist · installDist 성공, 2026-12-04).
FROM gradle-deps AS server
COPY . ./
RUN ./gradlew --no-daemon --max-workers=2 -Dorg.gradle.jvmargs="-Xmx2g" $GRADLE_RETRY_OPTS \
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
