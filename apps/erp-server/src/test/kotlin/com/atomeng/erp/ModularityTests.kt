package com.atomeng.erp

import com.atomeng.erp.architecture.ProductionClasses
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.modulith.core.ApplicationModule
import org.springframework.modulith.core.ApplicationModules
import org.springframework.modulith.docs.Documenter

/**
 * Spring Modulith 모듈 경계 검증 (설계 4장, 00-IMPL Step 1).
 * 순환 의존·비공개(internal) 패키지 접근이 있으면 실패한다 → CI 차단.
 */
class ModularityTests {

    @Test
    @DisplayName("Step1: ApplicationModules.verify() — 실제 코드베이스 모듈 경계 위반 0")
    fun verifiesModularStructure() {
        modules.verify()
        assertThat(modules.stream().map { m -> m.identifier.toString() })
            .contains("core", "fac", "hrq", "eqp", "cst", "fcd", "sal", "rpt", "qar", "dem", "ptl", "aip", "fld")
        // cst 는 core::api · hrq::api · fac::api 공개 타입만 참조(package-info allowedDependencies) — 위반 시 verify() 실패
        val cst = module("cst")
        assertThat(cst.namedInterfaces.getByName("api")).isPresent()
        val hrq = module("hrq")
        assertThat(hrq.namedInterfaces.getByName("api")).isPresent()
        // fac 는 다른 업무 모듈의 내부 타입을 참조하지 않는다(core::api 만 허용) — verify() 가 위반 시 실패
        val fac = module("fac")
        assertThat(fac.namedInterfaces.getByName("api")).isPresent()
        // fcd 는 core::api · hrq::api 공개 타입만 참조(CST 와는 이벤트 계약으로만 연결) — 위반 시 verify() 실패
        val fcd = module("fcd")
        assertThat(fcd.namedInterfaces.getByName("api")).isPresent()
        // eqp 는 core::api · hrq::api(조종자 자격, 2026-12-03) 만 허용(allowedDependencies) — CST 와는 eqp.equipment.returned 이벤트 계약만
        val eqp = module("eqp")
        assertThat(eqp.namedInterfaces.getByName("api")).isPresent()
        val core = module("core")
        assertThat(core.namedInterfaces.getByName("api")).isPresent()
    }

    @Test
    @DisplayName("TC-EQP-012: 다른 업무 모듈 → eqp 내부(api 외) 패키지 직접 참조 0건, eqp → 다른 업무 모듈(core::api · hrq::api 외) 참조 0건")
    fun eqpBoundary() {
        val classes = productionClasses()
        ArchRuleDefinition.noClasses()
            .that().resideOutsideOfPackage("com.atomeng.erp.eqp..")
            .should().dependOnClassesThat().resideInAnyPackage(
                "com.atomeng.erp.eqp.application..",
                "com.atomeng.erp.eqp.domain..", "com.atomeng.erp.eqp.adapter..",
            )
            .check(classes)
        ArchRuleDefinition.noClasses()
            .that().resideInAPackage("com.atomeng.erp.eqp..")
            // 2026-12-03: 조종자 자격은 hrq::api(PilotQualificationQuery)로만 — hrq 내부는 계속 금지
            .should().dependOnClassesThat().resideInAnyPackage(
                "com.atomeng.erp.fac..", "com.atomeng.erp.hrq.application..", "com.atomeng.erp.hrq.domain..",
                "com.atomeng.erp.hrq.adapter..",
                "com.atomeng.erp.cst..", "com.atomeng.erp.fcd..", "com.atomeng.erp.core.application..",
                "com.atomeng.erp.core.domain..", "com.atomeng.erp.core.adapter..",
            )
            .check(classes)
    }

    @Test
    @DisplayName("01-IMPL: sal 은 core::api · fac::api 만 참조, 다른 업무 모듈 → sal 은 PTL 의 sal::api 만(CST 는 이벤트 계약만)")
    fun salBoundary() {
        val sal = module("sal")
        assertThat(sal.namedInterfaces.getByName("api")).isPresent()
        val classes = productionClasses()
        ArchRuleDefinition.noClasses()
            .that().resideInAPackage("com.atomeng.erp.sal..")
            // RPT-07(보안 검토 2026-10-19): 책임기술자 자격은 hrq::api(HrqQueryApi)로만 — hrq 내부는 계속 금지
            .should().dependOnClassesThat().resideInAnyPackage(
                "com.atomeng.erp.hrq.application..",
                "com.atomeng.erp.hrq.domain..", "com.atomeng.erp.hrq.adapter..", "com.atomeng.erp.cst..",
                "com.atomeng.erp.fcd..", "com.atomeng.erp.eqp..", "com.atomeng.erp.core.application..",
                "com.atomeng.erp.core.domain..", "com.atomeng.erp.core.adapter..",
                "com.atomeng.erp.fac.application..", "com.atomeng.erp.fac.domain..", "com.atomeng.erp.fac.adapter..",
            )
            .check(classes)
        ArchRuleDefinition.noClasses()
            .that().resideOutsideOfPackages("com.atomeng.erp.sal..", "com.atomeng.erp.ptl..")
            .should().dependOnClassesThat().resideInAnyPackage("com.atomeng.erp.sal..")
            .check(classes)
        // 09 PTL 은 sal::api(SalEvents · SalQueryApi · 구독 계약)만 — sal 내부 0건
        ArchRuleDefinition.noClasses()
            .that().resideInAPackage("com.atomeng.erp.ptl..")
            .should().dependOnClassesThat().resideInAnyPackage(
                "com.atomeng.erp.sal.application..",
                "com.atomeng.erp.sal.domain..", "com.atomeng.erp.sal.adapter..",
            )
            .check(classes)
    }

    @Test
    @DisplayName("06-IMPL Step 0: rpt 는 core::api · fac::api · eqp::api · hrq::api(RPT-07 자격) 만 참조, 다른 업무 모듈 → rpt 는 rpt::api 만(현재 0건)")
    fun rptBoundary() {
        val rpt = module("rpt")
        assertThat(rpt.namedInterfaces.getByName("api")).isPresent()
        val classes = productionClasses()
        ArchRuleDefinition.noClasses()
            .that().resideInAPackage("com.atomeng.erp.rpt..")
            // RPT-07(보안 검토 2026-10-19): 책임기술자 자격은 hrq::api(HrqQueryApi)로만 — hrq 내부는 계속 금지
            .should().dependOnClassesThat().resideInAnyPackage(
                "com.atomeng.erp.hrq.application..",
                "com.atomeng.erp.hrq.domain..", "com.atomeng.erp.hrq.adapter..", "com.atomeng.erp.cst..",
                "com.atomeng.erp.fcd..", "com.atomeng.erp.sal..", "com.atomeng.erp.core.application..",
                "com.atomeng.erp.core.domain..", "com.atomeng.erp.core.adapter..",
                "com.atomeng.erp.fac.application..", "com.atomeng.erp.fac.domain..", "com.atomeng.erp.fac.adapter..",
                "com.atomeng.erp.eqp.application..", "com.atomeng.erp.eqp.domain..", "com.atomeng.erp.eqp.adapter..",
            )
            .check(classes)
        ArchRuleDefinition.noClasses()
            .that().resideOutsideOfPackage("com.atomeng.erp.rpt..")
            .should().dependOnClassesThat().resideInAnyPackage(
                "com.atomeng.erp.rpt.application..",
                "com.atomeng.erp.rpt.domain..", "com.atomeng.erp.rpt.adapter..",
            )
            .check(classes)
    }

    @Test
    @DisplayName("07-IMPL: qar 는 core::api · rpt::api 만 참조(RptRevisionQuery · 구독 계약), 다른 모듈 → qar 내부 0건, rpt → qar 0건(이벤트만)")
    fun qarBoundary() {
        val qar = module("qar")
        assertThat(qar.namedInterfaces.getByName("api")).isPresent()
        val classes = productionClasses()
        ArchRuleDefinition.noClasses()
            .that().resideInAPackage("com.atomeng.erp.qar..")
            // RPT-07(보안 검토 2026-10-19): 책임기술자 자격은 hrq::api(HrqQueryApi)로만 — hrq 내부는 계속 금지
            .should().dependOnClassesThat().resideInAnyPackage(
                "com.atomeng.erp.hrq.application..",
                "com.atomeng.erp.hrq.domain..", "com.atomeng.erp.hrq.adapter..", "com.atomeng.erp.cst..",
                "com.atomeng.erp.fcd..", "com.atomeng.erp.sal..", "com.atomeng.erp.fac..", "com.atomeng.erp.eqp..",
                "com.atomeng.erp.core.application..", "com.atomeng.erp.core.domain..", "com.atomeng.erp.core.adapter..",
                "com.atomeng.erp.rpt.application..", "com.atomeng.erp.rpt.domain..", "com.atomeng.erp.rpt.adapter..",
            )
            .check(classes)
        ArchRuleDefinition.noClasses()
            .that().resideOutsideOfPackage("com.atomeng.erp.qar..")
            .should().dependOnClassesThat().resideInAnyPackage("com.atomeng.erp.qar..")
            .check(classes)
    }

    @Test
    @DisplayName("10-IMPL Step 1: dem 은 core::api · fac::api · hrq::api 만 참조, 다른 업무 모듈 → dem 0건(FAC 와는 이벤트 계약만)")
    fun demBoundary() {
        val dem = module("dem")
        assertThat(dem.namedInterfaces.getByName("api")).isPresent()
        val classes = productionClasses()
        ArchRuleDefinition.noClasses()
            .that().resideInAPackage("com.atomeng.erp.dem..")
            .should().dependOnClassesThat().resideInAnyPackage(
                "com.atomeng.erp.cst..", "com.atomeng.erp.fcd..",
                "com.atomeng.erp.sal..", "com.atomeng.erp.eqp..", "com.atomeng.erp.rpt..", "com.atomeng.erp.qar..",
                "com.atomeng.erp.core.application..", "com.atomeng.erp.core.domain..", "com.atomeng.erp.core.adapter..",
                "com.atomeng.erp.fac.application..", "com.atomeng.erp.fac.domain..", "com.atomeng.erp.fac.adapter..",
                "com.atomeng.erp.hrq.application..", "com.atomeng.erp.hrq.domain..", "com.atomeng.erp.hrq.adapter..",
            )
            .check(classes)
        ArchRuleDefinition.noClasses()
            .that().resideOutsideOfPackage("com.atomeng.erp.dem..")
            .should().dependOnClassesThat().resideInAnyPackage("com.atomeng.erp.dem..")
            .check(classes)
    }

    @Test
    @DisplayName("09-IMPL Step 1: ptl 은 core::api · fac::api · rpt::api · sal::api 만 참조, 다른 업무 모듈 → ptl 0건(SAL 과는 이벤트 계약만)")
    fun ptlBoundary() {
        val ptl = module("ptl")
        assertThat(ptl.namedInterfaces.getByName("api")).isPresent()
        val classes = productionClasses()
        ArchRuleDefinition.noClasses()
            .that().resideInAPackage("com.atomeng.erp.ptl..")
            // RPT-07(보안 검토 2026-10-19): 책임기술자 자격은 hrq::api(HrqQueryApi)로만 — hrq 내부는 계속 금지
            .should().dependOnClassesThat().resideInAnyPackage(
                "com.atomeng.erp.hrq.application..",
                "com.atomeng.erp.hrq.domain..", "com.atomeng.erp.hrq.adapter..", "com.atomeng.erp.cst..",
                "com.atomeng.erp.fcd..", "com.atomeng.erp.eqp..", "com.atomeng.erp.qar..", "com.atomeng.erp.dem..",
                "com.atomeng.erp.core.application..", "com.atomeng.erp.core.domain..", "com.atomeng.erp.core.adapter..",
                "com.atomeng.erp.fac.application..", "com.atomeng.erp.fac.domain..", "com.atomeng.erp.fac.adapter..",
                "com.atomeng.erp.rpt.application..", "com.atomeng.erp.rpt.domain..", "com.atomeng.erp.rpt.adapter..",
                "com.atomeng.erp.sal.application..", "com.atomeng.erp.sal.domain..", "com.atomeng.erp.sal.adapter..",
            )
            .check(classes)
        ArchRuleDefinition.noClasses()
            .that().resideOutsideOfPackage("com.atomeng.erp.ptl..")
            .should().dependOnClassesThat().resideInAnyPackage("com.atomeng.erp.ptl..")
            .check(classes)
    }

    @Test
    @DisplayName("11-IMPL Step 1: aip 는 core::api 만 참조, 다른 업무 모듈 → aip 는 aip::api 만(RPT · QAR 동기 Job)")
    fun aipBoundary() {
        val aip = module("aip")
        assertThat(aip.namedInterfaces.getByName("api")).isPresent()
        val classes = productionClasses()
        ArchRuleDefinition.noClasses()
            .that().resideInAPackage("com.atomeng.erp.aip..")
            .should().dependOnClassesThat().resideInAnyPackage(
                "com.atomeng.erp.fac..", "com.atomeng.erp.hrq..",
                "com.atomeng.erp.cst..", "com.atomeng.erp.fcd..", "com.atomeng.erp.eqp..", "com.atomeng.erp.sal..",
                "com.atomeng.erp.rpt..", "com.atomeng.erp.qar..", "com.atomeng.erp.dem..", "com.atomeng.erp.ptl..",
                "com.atomeng.erp.core.application..", "com.atomeng.erp.core.domain..", "com.atomeng.erp.core.adapter..",
            )
            .check(classes)
        ArchRuleDefinition.noClasses()
            .that().resideOutsideOfPackage("com.atomeng.erp.aip..")
            .should().dependOnClassesThat().resideInAnyPackage(
                "com.atomeng.erp.aip.application..",
                "com.atomeng.erp.aip.domain..", "com.atomeng.erp.aip.adapter..",
            )
            .check(classes)
        // 소비자는 RPT(AI 소견 초안) · QAR(AI 검토) · FLD(사진 균열 정밀 분석)뿐
        ArchRuleDefinition.noClasses()
            .that().resideOutsideOfPackages(
                "com.atomeng.erp.aip..", "com.atomeng.erp.rpt..", "com.atomeng.erp.qar..",
                "com.atomeng.erp.fld..",
            )
            .should().dependOnClassesThat().resideInAnyPackage("com.atomeng.erp.aip..")
            .check(classes)
    }

    @Test
    @DisplayName("05-IMPL: fld 는 core::api · fac::api · eqp::api · aip::api 만 참조, 다른 모듈 → fld 는 fld::api 만(RPT 스냅샷 · QAR 사진)")
    fun fldBoundary() {
        val fld = module("fld")
        assertThat(fld.namedInterfaces.getByName("api")).isPresent()
        val classes = productionClasses()
        ArchRuleDefinition.noClasses()
            .that().resideInAPackage("com.atomeng.erp.fld..")
            // RPT-07(보안 검토 2026-10-19): 책임기술자 자격은 hrq::api(HrqQueryApi)로만 — hrq 내부는 계속 금지
            .should().dependOnClassesThat().resideInAnyPackage(
                "com.atomeng.erp.hrq.application..",
                "com.atomeng.erp.hrq.domain..", "com.atomeng.erp.hrq.adapter..", "com.atomeng.erp.cst..",
                "com.atomeng.erp.fcd..", "com.atomeng.erp.sal..", "com.atomeng.erp.rpt..", "com.atomeng.erp.qar..",
                "com.atomeng.erp.dem..", "com.atomeng.erp.ptl..",
                "com.atomeng.erp.core.application..", "com.atomeng.erp.core.domain..", "com.atomeng.erp.core.adapter..",
                "com.atomeng.erp.fac.application..", "com.atomeng.erp.fac.domain..", "com.atomeng.erp.fac.adapter..",
                "com.atomeng.erp.eqp.application..", "com.atomeng.erp.eqp.domain..", "com.atomeng.erp.eqp.adapter..",
                "com.atomeng.erp.aip.application..", "com.atomeng.erp.aip.domain..", "com.atomeng.erp.aip.adapter..",
            )
            .check(classes)
        ArchRuleDefinition.noClasses()
            .that().resideOutsideOfPackage("com.atomeng.erp.fld..")
            .should().dependOnClassesThat().resideInAnyPackage(
                "com.atomeng.erp.fld.application..",
                "com.atomeng.erp.fld.domain..", "com.atomeng.erp.fld.adapter..",
            )
            .check(classes)
        // FAC · CST 는 fld 를 참조하지 않는다(이벤트 계약만) — fld::api 소비자는 RPT · QAR
        ArchRuleDefinition.noClasses()
            .that().resideOutsideOfPackages("com.atomeng.erp.fld..", "com.atomeng.erp.rpt..", "com.atomeng.erp.qar..")
            .should().dependOnClassesThat().resideInAnyPackage("com.atomeng.erp.fld..")
            .check(classes)
    }

    @Test
    @DisplayName("Step1 DoD(음성 테스트): fld 가 rpt 내부(domain) 타입을 참조하면 verify() 실패")
    fun detectsBoundaryViolation() {
        val includeTests = ImportOption { true }
        val fixture = ApplicationModules.of("com.atomeng.erp.fixture.violation", includeTests)
        assertThatThrownBy { fixture.verify() }
            .hasMessageContaining("fld")
            .hasMessageContaining("com.atomeng.erp.fixture.violation.rpt.domain.Report")
    }

    @Test
    @DisplayName("Step1 DoD(양성 테스트): 허용된 named interface(rpt::api) 만 쓰면 통과")
    fun allowsNamedInterfaceDependency() {
        val includeTests = ImportOption { true }
        ApplicationModules.of("com.atomeng.erp.fixture.allowed", includeTests).verify()
    }

    @Test
    @DisplayName("Step1: 모듈 문서(PlantUML·Canvas) 생성 → build/spring-modulith-docs")
    fun writesDocumentation() {
        Documenter(modules, Documenter.Options.defaults().withOutputFolder("build/spring-modulith-docs"))
            .writeModulesAsPlantUml()
            .writeIndividualModulesAsPlantUml()
            .writeModuleCanvases()
    }

    companion object {
        @JvmField
        val modules: ApplicationModules = ApplicationModules.of(ErpServerApplication::class.java)

        /** 원본의 `modules.stream().filter(id == name).findFirst().orElseThrow()` 와 같다. */
        private fun module(name: String): ApplicationModule =
            modules.stream().filter { m -> m.identifier.toString() == name }.findFirst().orElseThrow()

        /**
         * 운영 클래스 그래프(시험 제외). 예전에는 시험마다 `ClassFileImporter().importPackages("com.atomeng.erp")` 로 새로 읽었다(8회).
         * 묶음 U(2026-12-03): 시험 JVM 공유 그래프 [ProductionClasses](erp + common, 한 번 읽기)를 쓴다. common 은 erp 에 의존하지
         * 않으므로 아래 erp 패키지 규칙의 결과는 같다.
         */
        private fun productionClasses() = ProductionClasses.get()
    }
}
