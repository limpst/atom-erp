package com.atomeng.erp

import com.atomeng.erp.architecture.ProductionClasses
import com.atomeng.erp.cst.adapter.out.persistence.BillingJdbc
import com.atomeng.erp.cst.adapter.out.persistence.CstJdbc
import com.tngtech.archunit.lang.ArchRule
import com.tngtech.archunit.lang.CompositeArchRule
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields
import java.util.UUID
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.web.bind.annotation.RestController

/**
 * 헥사고날·라이브러리 규칙 (00-IMPL Step 1 ArchitectureRulesTest, ATOM-LIB-001 §9 R1).
 * 프로덕션 클래스만 분석한다(테스트 픽스처 제외).
 *
 * Kotlin 전환(2026-11-29): 규칙은 static 필드여야 하므로 companion object 의 @JvmField 로 둔다.
 * 단일 쓰기 규칙(callMethod)은 JVM 이름 · 인자 형이 정확히 맞아야 잡힌다. Kotlin 에서 `internal` 이면 이름이
 * `insertLedger$cst` 로 바뀌고 기본값 인자를 붙이면 descriptor 가 바뀌어 규칙이 아무것도 잡지 못한 채 통과한다.
 * 그래서 같은 규칙에 "그 signature 의 public 메서드가 실제로 있다" 검사를 묶었다(없으면 failOnEmptyShould 로 실패).
 *
 * 묶음 U(2026-12-03): 예전에는 `@AnalyzeClasses(packages = [erp, common], DoNotIncludeTests)` + `@ArchTest` 필드로 ArchUnit
 * JUnit 엔진이 클래스 그래프를 따로 읽었다. 지금은 같은 범위 · 같은 규칙을 JUnit `@Test` 로 돌리고, 그래프는 시험 JVM 공유
 * [ProductionClasses](ModularityTests · ApiNullabilityContractTest 와 한 번 읽기)를 쓴다. 규칙 이름 = 시험 이름 그대로.
 */
class ArchitectureRulesTest {

    @Test
    fun domainIsPure() = domainIsPure.check(ProductionClasses.get())

    @Test
    fun controllersOnlyInAdapterIn() = controllersOnlyInAdapterIn.check(ProductionClasses.get())

    @Test
    fun noFieldInjection() = noFieldInjection.check(ProductionClasses.get())

    @Test
    fun commonDoesNotDependOnErpModules() = commonDoesNotDependOnErpModules.check(ProductionClasses.get())

    @Test
    fun cstLedgerSingleWriter() = cstLedgerSingleWriter.check(ProductionClasses.get())

    @Test
    fun cstBillingSingleWriter() = cstBillingSingleWriter.check(ProductionClasses.get())

    companion object {
        @JvmField
        val domainIsPure: ArchRule = noClasses()
            .that().resideInAPackage("com.atomeng.erp..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                "org.springframework..", "jakarta.servlet..", "..adapter..", "..application..",
            )
            .because("도메인 계층은 프레임워크 독립 (설계 17.1). jakarta.persistence 는 실용 타협으로 허용(ADR-003)")

        @JvmField
        val controllersOnlyInAdapterIn: ArchRule = classes()
            .that().areAnnotatedWith(RestController::class.java)
            .and().resideInAPackage("com.atomeng.erp..")
            .should().resideInAPackage("..adapter.in.web..")

        @JvmField
        val noFieldInjection: ArchRule = noFields()
            .should().beAnnotatedWith(Autowired::class.java)
            .because("생성자 주입만 허용")

        @JvmField
        val commonDoesNotDependOnErpModules: ArchRule = noClasses()
            .that().resideInAPackage("com.atomeng.common..")
            .should().dependOnClassesThat().resideInAPackage("com.atomeng.erp..")
            .because("R1: 공통 → 특화 import 금지 (ATOM-LIB-001 §9)")

        @JvmField
        val cstLedgerSingleWriter: ArchRule = CompositeArchRule.of(
            noClasses()
                .that().resideInAPackage("com.atomeng.erp.cst..")
                .and().doNotHaveFullyQualifiedName("com.atomeng.erp.cst.application.CostLedgerService")
                .should().callMethod(CstJdbc::class.java, "insertLedger", CstJdbc.LedgerRow::class.java)
                .because("08-IMPL Step 6 DoD: 원가 원장 쓰기 진입점은 CostLedgerService 하나"),
        ).and(
            methods()
                .that().areDeclaredIn(CstJdbc::class.java).and().haveName("insertLedger")
                .and().haveRawParameterTypes(CstJdbc.LedgerRow::class.java)
                .should().bePublic()
                .because("단일 쓰기 규칙이 가리키는 signature 가 실제로 있어야 규칙이 의미를 가진다(Kotlin internal · 기본값 인자 대비)"),
        )

        @JvmField
        val cstBillingSingleWriter: ArchRule = CompositeArchRule.of(
            noClasses()
                .that().resideInAPackage("com.atomeng.erp.cst..")
                .and().doNotHaveFullyQualifiedName("com.atomeng.erp.cst.application.BillingService")
                .should().callMethod(BillingJdbc::class.java, "insertAllocation", BillingJdbc.AllocationRow::class.java)
                .orShould().callMethod(BillingJdbc::class.java, "insertInvoice", BillingJdbc.InvoiceRow::class.java, UUID::class.java)
                .because("CST 청구 · 수금(docs/CST_BILLING_COLLECTION_DESIGN.md): 청구 · 배분 쓰기 진입점은 BillingService 하나"),
        ).and(
            methods()
                .that().areDeclaredIn(BillingJdbc::class.java).and().haveName("insertAllocation")
                .and().haveRawParameterTypes(BillingJdbc.AllocationRow::class.java)
                .should().bePublic()
                .because("단일 쓰기 규칙이 가리키는 signature 가 실제로 있어야 규칙이 의미를 가진다(Kotlin internal · 기본값 인자 대비)"),
        ).and(
            methods()
                .that().areDeclaredIn(BillingJdbc::class.java).and().haveName("insertInvoice")
                .and().haveRawParameterTypes(BillingJdbc.InvoiceRow::class.java, UUID::class.java)
                .should().bePublic()
                .because("단일 쓰기 규칙이 가리키는 signature 가 실제로 있어야 규칙이 의미를 가진다(Kotlin internal · 기본값 인자 대비)"),
        )
    }
}
