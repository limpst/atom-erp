// 루트 빌드: 모든 Java 서브프로젝트 공통 규약 (00-IMPL Step 1의 convention plugin을 루트 subprojects 블록으로 단순화)
plugins {
    base
    // Kotlin 전환(2026-11-29): 모든 Java 서브프로젝트에 Kotlin JVM · spring(all-open) · jpa(no-arg) 를 붙인다.
    // Java 와 Kotlin 은 한 모듈 안에서 같이 컴파일된다(Kotlin 이 먼저, Java 가 Kotlin 클래스를 본다).
    kotlin("jvm") version "2.4.21" apply false
    kotlin("plugin.spring") version "2.4.21" apply false
    kotlin("plugin.jpa") version "2.4.21" apply false
}

val libs = the<org.gradle.accessors.dm.LibrariesForLibs>()

subprojects {
    group = "com.atomeng"
    version = "0.1.0-SNAPSHOT"

    pluginManager.withPlugin("java") {
        tasks.withType<JavaCompile>().configureEach {
            // JDK 21 툴체인이 없는 환경(JBR 25)에서도 Java 21 바이트코드를 만든다(--release 21).
            // JDK 21이 설치된 CI에서는 java.toolchain.languageVersion = 21 로 바꿔도 된다.
            options.release.set(21)
            options.encoding = "UTF-8"
            options.compilerArgs.addAll(listOf("-parameters", "-Xlint:all,-processing,-serial,-this-escape", "-Werror"))
        }
        tasks.withType<Test>().configureEach {
            useJUnitPlatform()
            // 성능 · 부하 시험(@Tag("perf"), 묶음 Y1 2026-12-04): 기본 시험 묶음에서 뺀다. -PincludePerf 면 같이 돌고 매번 다시 돈다.
            //   예: kgradle.sh :apps:erp-server:test -PincludePerf --tests 'com.atomeng.perf.*'  (docs/PERFORMANCE_BASELINE_20261204.md)
            if (providers.gradleProperty("includePerf").isPresent) {
                outputs.upToDateWhen { false }
            } else {
                useJUnitPlatform { excludeTags("perf") }
            }
            systemProperty("file.encoding", "UTF-8")
            systemProperty("user.timezone", "UTC")
            systemProperty("java.awt.headless", "true")
            systemProperty("atom.repo.root", rootDir.absolutePath)
            jvmArgs("-XX:+EnableDynamicAgentLoading", "-Xshare:off")
            // 2026-12-03: 고도화로 Spring 시험 context · ArchUnit 클래스 그래프 시험이 늘어 기본 힙(512m)에서 CI OOM(erp-server 시험 JVM). erp-server 만 2g 로.
            if (project.path == ":apps:erp-server") maxHeapSize = "2g"   // 모듈 시험은 기본값 — 로컬 kgradle 상한 5G 안
            testLogging {
                events("failed", "skipped")
                exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            }
        }
        apply(plugin = "org.jetbrains.kotlin.jvm")
        apply(plugin = "org.jetbrains.kotlin.plugin.spring")
        apply(plugin = "org.jetbrains.kotlin.plugin.jpa")
        extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
            compilerOptions {
                jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
                javaParameters.set(true)              // = javac -parameters (Spring 바인딩 · SpEL #이름)
                allWarningsAsErrors.set(true)         // = javac -Werror
                // -Xemit-jvm-type-annotations: List<@Valid X> · List<@NotNull BigDecimal> 의 원소 제약을 Java 처럼 bytecode 에 남긴다
                // (Hibernate Validator 가 읽는 TYPE_USE annotation, sal 전환 때 javap 로 확인). 없으면 Kotlin 이 버린다.
                freeCompilerArgs.addAll("-Xjsr305=strict", "-Xemit-jvm-type-annotations")
            }
        }
        extensions.configure<org.jetbrains.kotlin.allopen.gradle.AllOpenExtension> {
            annotation("jakarta.persistence.Entity")
            annotation("jakarta.persistence.MappedSuperclass")
            annotation("jakarta.persistence.Embeddable")
        }
        dependencies {
            "implementation"("org.jetbrains.kotlin:kotlin-reflect")
            "implementation"("com.fasterxml.jackson.module:jackson-module-kotlin")
            "testImplementation"("org.jetbrains.kotlin:kotlin-test-junit5")
            "implementation"(platform(libs.spring.boot.bom))
            "implementation"(platform(libs.modulith.bom))
            "testImplementation"(platform(libs.spring.boot.bom))
            "testImplementation"("org.springframework.boot:spring-boot-starter-test")
            "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
            // 보안 패치 고정(묶음 AF 2026-12-04, docs/SECURITY_REVIEW_20261204.md §7). 판은 gradle/libs.versions.toml.
            // Spring Boot BOM 을 platform() 으로 들이므로 BOM 속성(tomcat.version · jackson-bom.version · postgresql.version)은
            // 먹지 않는다(그건 io.spring.dependency-management 플러그인 방식). 대신 같은 효과를 내는 Gradle 방식:
            // 더 높은 판의 platform · constraint 를 더하면 Gradle 이 높은 판을 고른다(낮추지는 못함 → BOM 이 따라오면 자연히 무의미).
            "implementation"(platform(libs.jackson.bom))
            constraints {
                listOf("tomcat-embed-core", "tomcat-embed-el", "tomcat-embed-websocket").forEach { artifact ->
                    add("implementation", "org.apache.tomcat.embed:$artifact:${libs.versions.tomcat.get()}") {
                        because("Spring Boot 3.5.16 BOM 의 Tomcat 10.1.55 취약점(GHSA-f525-44xv-f2qj 등) — 고친 판 10.1.59 이상")
                    }
                }
                add("implementation", "org.postgresql:postgresql:${libs.versions.postgresql.get()}") {
                    because("Spring Boot 3.5.16 BOM 의 PostgreSQL JDBC 42.7.11 취약점(GHSA-j92g-9f8w-j867) — 고친 판 42.7.12 이상")
                }
            }
        }
    }
}
