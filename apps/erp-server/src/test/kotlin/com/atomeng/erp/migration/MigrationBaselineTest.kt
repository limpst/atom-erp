package com.atomeng.erp.migration

import com.atomeng.erp.migration.Migrations.BaselineEntry
import com.atomeng.erp.migration.Migrations.Script
import java.util.Arrays
import java.util.function.Function
import java.util.stream.Collectors
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * Flyway 마이그레이션 번호 규칙 — 빌드 시점 검사(DB 불필요). README "마이그레이션 규칙".
 *
 * 1. 이름: `V<4자리 전역 번호>__<모듈>_<설명>.sql`, 모듈 접두 = 놓인 폴더의 모듈
 * 2. 번호는 모든 모듈 · ext 를 통틀어 유일
 * 3. 기준선(`db/migration-baseline.txt`)에 있는 파일은 그대로 존재하고 내용(sha256)이 같다 — 적용된 마이그레이션 수정 금지
 * 4. 기준선에 없는 새 파일은 번호가 기준선 최대 번호보다 커야 한다 — 이미 적용된 DB 에서 건너뛰거나 out-of-order 가 되는 추가 금지
 *
 * 기준선 갱신(릴리스 직전 · 새 마이그레이션 확정 시): `-PupdateMigrationBaseline` 으로 이 시험을 실행하면 파일을 다시 쓴다.
 */
class MigrationBaselineTest {

    @Test
    @DisplayName("모든 모듈의 마이그레이션이 클래스패스에 있다(모듈 13개 + ext)")
    fun allModulesPresent() {
        assertThat(scripts).isNotEmpty()
        assertThat(scripts.stream().filter { s -> !s.ext }.map { s -> s.module }.distinct())
            .containsExactlyInAnyOrderElementsOf(Migrations.MODULE_ORDER)
    }

    @Test
    @DisplayName("이름 규칙: V<4자리>__<모듈>_<설명>.sql, 모듈 접두 = 폴더 모듈(ext 는 알려진 모듈)")
    fun namingConvention() {
        val bad = ArrayList<String>()
        for (s in scripts) {
            if (s.version < 0) {
                bad.add(s.path + " — 이름 형식 위반(예: V0042__fac_add_column.sql)")
                continue
            }
            val parts = s.path.split("/")
            if (s.ext) {
                if (!Migrations.MODULE_ORDER.contains(s.module)) {
                    bad.add(s.path + " — ext 마이그레이션 접두가 알려진 모듈이 아님")
                }
            } else if (parts[2] != s.module) {
                bad.add(s.path + " — 접두 '" + s.module + "' ≠ 폴더 '" + parts[2] + "'")
            }
        }
        assertThat(bad).`as`("마이그레이션 이름 규칙 위반").isEmpty()
    }

    @Test
    @DisplayName("번호는 전역 유일(모듈 · ext 통틀어)")
    fun versionsUnique() {
        val byVersion: Map<Int, List<String>> = scripts.stream().filter { s -> s.version >= 0 }
            .collect(
                Collectors.groupingBy(
                    { s: Script -> s.version },
                    Collectors.mapping({ s: Script -> s.path }, Collectors.toList()),
                ),
            )
        assertThat(byVersion.entries.stream().filter { e -> e.value.size > 1 }.map { e -> e.toString() })
            .`as`("같은 번호를 쓰는 마이그레이션").isEmpty()
    }

    @Test
    @DisplayName("기준선 파일은 그대로 존재하고 내용이 바뀌지 않았다(적용된 마이그레이션 수정 금지)")
    fun baselineScriptsUnchanged() {
        val baseline: List<BaselineEntry> = Migrations.readBaseline()
        assertThat(baseline).`as`("db/migration-baseline.txt 비어 있음").isNotEmpty()
        val byPath: Map<String, Script> =
            scripts.stream().collect(Collectors.toMap({ s: Script -> s.path }, Function.identity()))
        val problems = ArrayList<String>()
        for (b in baseline) {
            val s: Script? = byPath[b.path]
            if (s == null) {
                problems.add(b.path + " — 기준선에 있으나 클래스패스에 없음(삭제 · 이름 변경 금지)")
            } else if (s.version != b.version || s.module != b.module) {
                problems.add(b.path + " — 번호/모듈이 기준선과 다름")
            } else if (s.sha256 != b.sha256) {
                problems.add(b.path + " — 내용이 기준선과 다름(이미 배포된 마이그레이션은 고치지 말고 새 번호로 추가)")
            }
        }
        assertThat(problems).`as`("기준선 위반").isEmpty()
    }

    @Test
    @DisplayName("새 마이그레이션 번호 > 기준선 최대 번호(out-of-order 추가 금지)")
    fun newMigrationsAboveBaseline() {
        val baseline: List<BaselineEntry> = Migrations.readBaseline()
        val max = Migrations.maxBaselineVersion(baseline)
        val known = baseline.stream().map { b -> b.path }.collect(Collectors.toSet())
        val low = scripts.stream().filter { s -> !known.contains(s.path) && s.version <= max }
            .map { s ->
                s.path + " (V" + s.versionText() + " ≤ 기준선 최대 V%04d — 다음 번호 V%04d 를 쓸 것)"
                    .format(max, max + 1)
            }
            .toList()
        assertThat(low).`as`("기준선보다 낮은 번호의 새 마이그레이션").isEmpty()
    }

    @Test
    @DisplayName("기준선 순서 = 모듈 의존 순서(core → fac → hrq → eqp → sal → fld → rpt → qar → cst → dem → ptl → aip → fcd)")
    fun baselineFollowsModuleDependencyOrder() {
        // 기준선(최초 일괄 재번호) 안에서는 모듈 순서가 단조여야 한다. 기준선 이후 추가분은 어느 모듈이든 다음 번호.
        val baseline: List<BaselineEntry> = Migrations.readBaseline()
        val rank = HashMap<String, Int>()
        for (i in 0 until Migrations.MODULE_ORDER.size) {
            rank.put(Migrations.MODULE_ORDER[i], i)
        }
        // 최초 재번호 범위(V0001~V0034)만 검사 — 이후 기준선 갱신분은 시간순
        val initial = baseline.stream().filter { b -> b.version <= INITIAL_RENUMBER_MAX }.toList()
        val ranks: IntArray = initial.stream().mapToInt { b -> rank.getOrDefault(b.module, -1) }.toArray()
        val sorted = ranks.clone()
        Arrays.sort(sorted)
        assertThat(ranks).`as`("최초 재번호 기준선의 모듈 순서").containsExactly(*sorted)
        assertThat(initial).hasSize(INITIAL_RENUMBER_MAX)
    }

    @Test
    @DisplayName("application.yml: out-of-order 금지, validate-on-migrate, postgis 프로필도 out-of-order 없음")
    fun flywayConfigForbidsOutOfOrder() {
        val s = Migrations.appFlywaySettings()
        assertThat(s.outOfOrder).isFalse()
        assertThat(s.validateOnMigrate).isTrue()
        assertThat(Migrations.postgisProfileFlyway()).doesNotContainKey("out-of-order")
        // 모든 모듈 위치가 기본 locations 에 있다
        // String.strip() = Character.isWhitespace 기준 trim
        val locs = Arrays.stream(s.locations).map { l -> l.trim { c -> Character.isWhitespace(c) } }.toList()
        for (m in Migrations.MODULE_ORDER) {
            assertThat(locs).contains("classpath:db/migration/$m")
        }
    }

    companion object {
        lateinit var scripts: List<Script>

        @JvmStatic
        @BeforeAll
        fun scan() {
            scripts = Migrations.scanClasspath()
            if (java.lang.Boolean.getBoolean("atom.migration.baseline.update")) {
                Migrations.writeBaseline(scripts)
            }
        }

        /** 2026-10 최초 일괄 재번호(V0001~V0034) */
        private const val INITIAL_RENUMBER_MAX = 34
    }
}
