// 업무 모듈 SAL 수주·영업 (설계 01 v0.3 / 01-IMPL, 스키마 sal, API /api/v1/sal)
// 다른 업무 모듈에는 core::api · fac::api 공개 타입으로만 의존 (Modulith allowedDependencies). CST 와는 sal.contract.signed 이벤트 계약만.
plugins { `java-library` }

dependencies {
    implementation(project(":common:common-core"))
    implementation(project(":common:common-web"))
    implementation(project(":common:common-identity"))
    implementation(project(":common:common-events"))
    implementation(project(":common:common-audit"))
    implementation(project(":modules:core"))   // core::api(ProjectCommandApi) — Modulith 가 api 외 참조를 차단
    implementation(project(":modules:fac"))    // fac::api(FacEvents.InspectionDueApproaching)
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-json")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.modulith:spring-modulith-api")
    implementation("org.springframework.data:spring-data-commons")   // common-web PageResponse

    testImplementation(project(":common:common-testing"))
    testImplementation(libs.wiremock)
    testImplementation("org.flywaydb:flyway-core")
    testImplementation("org.flywaydb:flyway-database-postgresql")
}

// Kotlin 전환: 요청 record 의 원소 제약(List<@Valid X> · List<@NotNull BigDecimal>)을 Java 와 같이 TYPE_USE annotation 으로
// bytecode 에 남긴다(Hibernate Validator 가 컨테이너 원소 제약을 읽는 곳). 이 플래그가 없으면 Kotlin 은 타입 인자 annotation 을 버린다.
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions.freeCompilerArgs.add("-Xemit-jvm-type-annotations")
}
