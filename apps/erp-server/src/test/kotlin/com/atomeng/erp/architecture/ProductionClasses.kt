package com.atomeng.erp.architecture

import com.tngtech.archunit.core.domain.JavaClasses
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import java.lang.ref.SoftReference

/**
 * 운영 코드(시험 제외) ArchUnit 클래스 그래프를 시험 JVM 안에서 한 번만 읽어 함께 쓴다(묶음 U, 2026-12-03).
 *
 * 예전에는 ArchitectureRulesTest(@AnalyzeClasses) · ModularityTests(시험마다 새로 import, 8회) · ApiNullabilityContractTest
 * (시험마다 1~2회)가 같은 그래프를 따로 읽었다. 읽을 때마다 수백 MB 가 잠깐 생겨 erp-server 시험 JVM(2g) 이 OOM 위험이었다.
 *
 * - 범위: `com.atomeng.erp` + `com.atomeng.common` (ModularityTests 는 예전에 erp 만 읽었다. common 은 erp 에 의존하지 않으므로
 *   (ArchitectureRulesTest.commonDoesNotDependOnErpModules) erp 패키지 규칙의 결과는 같다).
 * - 보관: [SoftReference]. 힙이 모자라면 GC 가 버리고, 다음 호출이 다시 읽는다(시험 결과는 같고 시간만 든다).
 * - Spring Modulith `ApplicationModules.of` 는 자기 static 캐시에 따로 읽는다(라이브러리 내부, 여기서 바꾸지 않는다).
 */
object ProductionClasses {

    private var cached: SoftReference<JavaClasses>? = null

    @Synchronized
    fun get(): JavaClasses {
        cached?.get()?.let { return it }
        val classes = ClassFileImporter()
            .withImportOption(ImportOption.DoNotIncludeTests())
            .importPackages("com.atomeng.erp", "com.atomeng.common")
        cached = SoftReference(classes)
        return classes
    }
}
