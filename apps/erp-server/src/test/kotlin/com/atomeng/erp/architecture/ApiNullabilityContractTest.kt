package com.atomeng.erp.architecture

import com.tngtech.archunit.core.domain.JavaClasses
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import kotlin.reflect.KClass
import kotlin.reflect.KFunction
import kotlin.reflect.KMutableProperty
import kotlin.reflect.KParameter
import kotlin.reflect.KType
import kotlin.reflect.KTypeParameter
import kotlin.reflect.KVariance
import kotlin.reflect.KVisibility
import kotlin.reflect.full.declaredMemberExtensionFunctions
import kotlin.reflect.full.declaredMemberFunctions
import kotlin.reflect.full.declaredMemberProperties
import kotlin.reflect.full.primaryConstructor
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * 모듈 사이 API(`com.atomeng.erp.<모듈>.api` 패키지)의 nullability 계약 고정 (KOTLIN_MIGRATION 규칙 10, 2026-12-03).
 * 범위에 common 라이브러리의 공개 port · SPI 도 넣는다(2026-12-03): `com.atomeng.common.*`(common-testing 제외)의 public
 * interface · record 중 업무 모듈(`com.atomeng.erp..`, 시험 제외) 코드가 구현하거나 부르는 형. 예: `ProjectScopeResolver` ·
 * `CurrentActor` · `DomainEvent` · `EventEnvelope` · `ObjectStorage`. annotation 은 뺀다(인자가 null 일 수 없다).
 *
 * kotlin-reflect 로 public 형 · 생성자 · 함수 · 속성의 인자 · 반환 · 필드 형(`?` = null 허용)을 뽑아
 * `docs/NULLABILITY_CONTRACT.md` 의 생성 구간과 줄 단위로 비교한다. 다르면 실패한다 — merge 에서 누가 `UUID?` 를 `UUID` 로
 * (또는 반대로) 바꾸면 여기서 드러난다. 의도한 변경이면 문서를 다시 만든다:
 * `tools/gen_nullability_contract.sh` (= `:apps:erp-server:test --tests '*ApiNullabilityContractTest*' -PupdateNullabilityContract`).
 */
class ApiNullabilityContractTest {

    @Test
    @DisplayName("api 패키지의 public 생성자 · 함수 · 속성 nullability 가 docs/NULLABILITY_CONTRACT.md 와 같다")
    fun apiNullabilityMatchesContract() {
        val generated = generate()
        val doc = repoRoot().resolve(DOC)
        if (System.getProperty(UPDATE_PROPERTY) == "true") {
            val text = Files.readString(doc, StandardCharsets.UTF_8)
            Files.writeString(doc, replaceBlock(text, generated), StandardCharsets.UTF_8)
        }
        val documented = block(Files.readString(doc, StandardCharsets.UTF_8))
        val gen = generated.lines()
        val removed = documented.filter { it !in gen }
        val added = gen.filter { it !in documented }
        assertThat(documented)
            .describedAs(
                "api nullability 가 문서와 다르다.\n문서에만 있음(바뀌거나 없어진 줄):\n%s\n코드에만 있음(새 줄):\n%s\n" +
                    "의도한 변경이면 tools/gen_nullability_contract.sh 로 %s 를 다시 만들고 함께 commit 한다.",
                removed.joinToString("\n"), added.joinToString("\n"), DOC,
            )
            .containsExactlyElementsOf(gen)
    }

    @Test
    @DisplayName("계약 표가 비어 있지 않다 — 모든 업무 모듈의 api 패키지가 잡힌다")
    fun contractCoversAllModules() {
        val modules = apiClasses().map { moduleOf(it) }.toSortedSet()
        assertThat(modules).containsAll(listOf("aip", "core", "cst", "dem", "eqp", "fac", "fcd", "fld", "hrq", "ptl", "qar", "rpt", "sal"))
    }

    @Test
    @DisplayName("계약 표가 common 공개 port · SPI 를 포함한다 — 업무 모듈이 구현하거나 부르는 interface · record 만, annotation · 시험 도구 제외")
    fun contractCoversCommonPorts() {
        val ports = commonPortClasses()
        val names = ports.map { it.java.name }
        assertThat(names).contains(
            "com.atomeng.common.identity.authz.ProjectScopeResolver",
            "com.atomeng.common.core.actor.CurrentActor",
            "com.atomeng.common.events.DomainEvent",
            "com.atomeng.common.events.EventEnvelope",
            "com.atomeng.common.evidence.ObjectStorage",
        )
        assertThat(names).noneMatch { it.startsWith("com.atomeng.common.testing.") }
        assertThat(ports).allMatch { (it.java.isInterface && !it.java.isAnnotation) || it.java.isRecord }
        assertThat(ports.map { libraryOf(it) }.toSortedSet())
            .containsAll(listOf("common-core", "common-events", "common-evidence", "common-identity"))
        assertThat(generate()).contains("\n### common-identity\n").contains("`ProjectScopeResolver`")
    }

    companion object {
        const val DOC = "docs/NULLABILITY_CONTRACT.md"
        const val UPDATE_PROPERTY = "atom.nullability.contract.update"
        const val BEGIN = "<!-- nullability-contract:begin (ApiNullabilityContractTest 가 만든다 · 손으로 고치지 않는다) -->"
        const val END = "<!-- nullability-contract:end -->"
        private val API_PACKAGE = Regex("""com\.atomeng\.erp\.(\w+)\.api(\..+)?""")
        private val COMMON_PACKAGE = Regex("""com\.atomeng\.common\.(\w+)(\..+)?""")
        private const val ERP_ROOT = "com.atomeng.erp."
        private val GENERATED_FUNCTIONS = setOf("equals", "hashCode", "toString", "copy")
        private val COMPONENT = Regex("""component\d+""")

        private fun repoRoot(): Path = Path.of(System.getProperty("atom.repo.root") ?: "../..").toAbsolutePath().normalize()

        /**
         * 운영 코드(시험 제외) — 업무 모듈 + common 라이브러리. static 에 두지 않는다: 같은 JVM 의 다른 ArchUnit 시험이
         * 클래스 그래프를 따로 읽으므로, 붙잡고 있으면 시험 JVM 힙이 모자란다(OOM 확인 2026-12-03).
         */
        private fun importProduction(): JavaClasses =
            ClassFileImporter().withImportOption(ImportOption.DoNotIncludeTests()).importPackages("com.atomeng.erp", "com.atomeng.common")

        /**
         * common 공개 port · SPI: `com.atomeng.common.*`(testing 제외)의 최상위 public interface · record 가운데
         * 업무 모듈 운영 코드가 의존(구현 · 호출 · 인자 · 필드)하는 형. annotation · object · 일반 class 는 뺀다.
         */
        fun commonPortClasses(imported: JavaClasses = importProduction()): List<KClass<*>> = imported
            .filter { c ->
                val m = COMMON_PACKAGE.matchEntire(c.packageName)
                m != null && m.groupValues[1] != "testing" && !c.name.contains('$') && c.simpleName != "package-info"
            }
            .filter { c -> c.directDependenciesToSelf.any { it.originClass.name.startsWith(ERP_ROOT) } }
            .map { Class.forName(it.name) }
            .filter { c -> java.lang.reflect.Modifier.isPublic(c.modifiers) && ((c.isInterface && !c.isAnnotation) || c.isRecord) }
            .onEach { c ->
                val kind = c.getAnnotation(Metadata::class.java)?.kind
                check(kind == 1) { "${c.name}: Kotlin class 가 아니다(Metadata.kind=$kind) — 계약 표 생성기를 넓혀야 한다" }
            }
            .map { it.kotlin }
            .filter { it.visibility == KVisibility.PUBLIC }
            .sortedBy { it.java.name }

        /** common 패키지 → 라이브러리 이름(`com.atomeng.common.identity.authz` → `common-identity`) */
        private fun libraryOf(k: KClass<*>): String =
            "common-" + (COMMON_PACKAGE.matchEntire(k.java.packageName)?.groupValues?.get(1) ?: error("common 패키지가 아니다: ${k.java.name}"))

        /** 최상위 api 형(파일 facade · 중첩 · 합성 클래스 제외) */
        fun apiClasses(imported: JavaClasses = importProduction()): List<KClass<*>> {
            return imported
                .filter { API_PACKAGE.matches(it.packageName) && !it.name.contains('$') && it.simpleName != "package-info" }
                .map { Class.forName(it.name) }
                .onEach { c ->
                    val kind = c.getAnnotation(Metadata::class.java)?.kind
                    check(kind == 1) {
                        "${c.name}: api 패키지에 Kotlin class 가 아닌 선언(top-level 함수 · Java 클래스, Metadata.kind=$kind) — 계약 표 생성기를 넓혀야 한다"
                    }
                }
                .map { it.kotlin }
                .filter { it.visibility == KVisibility.PUBLIC }
                .sortedBy { it.java.name }
        }

        private fun moduleOf(k: KClass<*>): String =
            API_PACKAGE.matchEntire(k.java.packageName)?.groupValues?.get(1) ?: error("api 패키지가 아니다: ${k.java.name}")

        /** 생성 구간 본문(머리말 · 모듈별 표 · common 라이브러리별 표) */
        fun generate(): String {
            val rowsByModule = sortedMapOf<String, MutableList<String>>()
            val rowsByLibrary = sortedMapOf<String, MutableList<String>>()
            var types = 0
            var params = 0
            var nullableParams = 0
            var commonTypes = 0
            val imported = importProduction()
            val tops = apiClasses(imported).map { it to rowsByModule.getOrPut(moduleOf(it)) { mutableListOf() } } +
                commonPortClasses(imported).map { it to rowsByLibrary.getOrPut(libraryOf(it)) { mutableListOf() } }
            for ((top, rows) in tops) {
                for (k in withNested(top)) {
                    types++
                    if (top.java.packageName.startsWith("com.atomeng.common.")) commonTypes++
                    for (m in members(k)) {
                        params += m.params.size
                        nullableParams += m.params.count { it.endsWith("?") }
                        rows += "| `${typeName(k)}` | ${m.kind} | `${m.name}` | " +
                            (if (m.params.isEmpty()) "—" else m.params.joinToString(", ") { "`$it`" }) + " | " +
                            (m.result?.let { "`$it`" } ?: "—") + " |"
                    }
                }
            }
            val out = StringBuilder()
            out.append("형 ").append(types).append("개 · 멤버 ")
                .append(rowsByModule.values.sumOf { it.size } + rowsByLibrary.values.sumOf { it.size })
                .append("개 · 인자 · 필드 ").append(params).append("개 중 null 허용 ").append(nullableParams).append("개\n")
            out.append("그중 common 공개 port · SPI: 라이브러리 ").append(rowsByLibrary.size).append("개 · 형 ").append(commonTypes)
                .append("개 · 멤버 ").append(rowsByLibrary.values.sumOf { it.size }).append("개\n")
            for ((module, rows) in rowsByModule + rowsByLibrary) {
                out.append("\n### ").append(module).append("\n\n")
                out.append("| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |\n")
                out.append("|---|---|---|---|---|\n")
                rows.forEach { out.append(it).append('\n') }
            }
            return out.toString().trimEnd('\n')
        }

        private fun withNested(k: KClass<*>): List<KClass<*>> =
            listOf(k) + k.nestedClasses
                .filter { it.visibility == KVisibility.PUBLIC }
                .sortedBy { it.java.name }
                .flatMap { withNested(it) }

        private class Member(val kind: String, val name: String, val params: List<String>, val result: String?) {
            val sortKey = "$kind $name(${params.joinToString(",")})"
        }

        private fun members(k: KClass<*>): List<Member> {
            val out = mutableListOf<Member>()
            val ctorProps = k.primaryConstructor?.parameters?.mapNotNull { it.name }?.toSet() ?: emptySet()
            for (c in k.constructors) {
                if (c.visibility != KVisibility.PUBLIC) continue
                out += Member("constructor", "<init>", params(c), null)
            }
            for (p in k.declaredMemberProperties) {
                if (p.visibility != KVisibility.PUBLIC || p.name in ctorProps) continue
                out += Member(if (p is KMutableProperty<*>) "var" else "val", p.name, emptyList(), render(p.returnType))
            }
            for (f in k.declaredMemberFunctions + k.declaredMemberExtensionFunctions) {
                if (f.visibility != KVisibility.PUBLIC || f.name in GENERATED_FUNCTIONS || COMPONENT.matches(f.name)) continue
                val tps = if (f.typeParameters.isEmpty()) "" else f.typeParameters.joinToString(", ", "<", "> ") { it.name }
                out += Member("fun", tps + f.name, params(f), render(f.returnType))
            }
            return out.sortedBy { it.sortKey }
        }

        private fun params(f: KFunction<*>): List<String> = f.parameters
            .filter { it.kind != KParameter.Kind.INSTANCE }
            .map { p ->
                val name = if (p.kind == KParameter.Kind.EXTENSION_RECEIVER) "<receiver>" else p.name ?: "_"
                (if (p.isVararg) "vararg " else "") + name + ": " + render(p.type)
            }

        /** 형 이름 — 패키지는 빼고 중첩 경로만(`FacQueryApi.BuildingSummary`, `List<UUID?>`) */
        fun render(t: KType): String {
            val base = when (val c = t.classifier) {
                is KClass<*> -> typeName(c)
                is KTypeParameter -> c.name
                else -> t.toString()
            }
            val args = if (t.arguments.isEmpty()) "" else t.arguments.joinToString(", ", "<", ">") { a ->
                val at = a.type ?: return@joinToString "*"
                when (a.variance) {
                    KVariance.IN -> "in "
                    KVariance.OUT -> "out "
                    else -> ""
                } + render(at)
            }
            return base + args + if (t.isMarkedNullable) "?" else ""
        }

        private fun typeName(c: KClass<*>): String {
            val q = c.qualifiedName ?: return c.java.name
            val pkg = c.java.`package`?.name ?: ""
            // kotlin 매핑 형(kotlin.collections.List 등)은 java 패키지가 달라 qualifiedName 의 소문자 구간을 뺀다
            return if (q.startsWith("$pkg.")) q.removePrefix("$pkg.") else q.split('.').dropWhile { it.first().isLowerCase() }.joinToString(".")
        }

        private fun block(text: String): List<String> {
            val b = text.indexOf(BEGIN)
            val e = text.indexOf(END)
            check(b >= 0 && e > b) { "$DOC 에 생성 구간 표시($BEGIN … $END)가 없다" }
            return text.substring(b + BEGIN.length, e).trim('\n').lines()
        }

        private fun replaceBlock(text: String, generated: String): String {
            val b = text.indexOf(BEGIN)
            val e = text.indexOf(END)
            check(b >= 0 && e > b) { "$DOC 에 생성 구간 표시($BEGIN … $END)가 없다" }
            return text.substring(0, b + BEGIN.length) + "\n" + generated + "\n" + text.substring(e)
        }
    }
}
