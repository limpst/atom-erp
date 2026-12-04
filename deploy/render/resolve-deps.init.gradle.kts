// Docker 이미지 빌드 전용 init script(묶음 Y1, 2026-12-04): 외부 의존성(POM · jar)을 소스 없이 미리 받는다.
// 저장소 빌드 파일은 바꾸지 않는다. Dockerfile 의 gradle-deps 단계가 "빌드 파일만" 복사한 트리에서 부른다.
//   ./gradlew --init-script deploy/render/resolve-deps.init.gradle.kts resolveDependencies
// 왜: 소스가 바뀌면 `COPY . ./` 뒤의 Gradle 층이 매번 다시 돌아 Maven Central 에서 전부 다시 받는다(2026-12-04 CI 429).
//      빌드 파일이 같으면 이 층은 캐시(gha · Render 층 캐시)에서 그대로 나오고, Maven Central 을 부르지 않는다.
// 범위: 모든 프로젝트의 "resolve 가능한" configuration 에서 외부 모듈(ModuleComponentIdentifier)만. 프로젝트 사이 의존(:modules:*)은
//      빌드하지 않는다(소스가 없다). lenient 가 아니다 — 429 같은 내려받기 실패는 이 task 를 실패시켜 Dockerfile 의 재시도 루프가 받는다.
allprojects {
    val confs = configurations
    tasks.register("resolveDependencies") {
        group = "build setup"
        description = "외부 의존성(POM · jar)을 GRADLE_USER_HOME 캐시에 미리 받는다(Docker 의존성 층)."
        doLast {
            var files = 0
            confs.filter { it.isCanBeResolved }.forEach { c ->
                files += c.incoming.artifactView {
                    componentFilter { it is org.gradle.api.artifacts.component.ModuleComponentIdentifier }
                }.files.files.size
            }
            println("[resolve-deps] ${path} 외부 파일 $files 개")
        }
    }
}
