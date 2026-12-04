package com.atomeng.erp.policy

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.properties.bind.Binder
import org.springframework.boot.context.properties.bind.PropertySourcesPlaceholdersResolver
import org.springframework.boot.context.properties.source.ConfigurationPropertySources
import org.springframework.boot.env.YamlPropertySourceLoader
import org.springframework.core.env.PropertySource
import org.springframework.core.io.ClassPathResource
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.scheduling.support.CronExpression

/**
 * 점검 도래 자동 영업 정기 실행 설정(2026-12-03 묶음 T) — application.yml 의 `atom.sal.due-auto-lead.*` 와
 * DueAutoLeadScheduler(@Scheduled · @ConditionalOnProperty)가 같은 키 · 같은 기본값을 쓰는지 확인한다.
 * 업무 on/off(DB sal.due_auto_lead_setting.enabled, 기본 false)는 SalDueAutoLeadIntegrationTest 가 본다.
 */
class SalDueAutoLeadSchedulerPropertiesTest {

    @Test
    @DisplayName("yml 기본값: scheduler-enabled=true · cron '0 30 2 * * *' — 다음 실행은 Asia/Seoul 02:30")
    fun ymlDefaults() {
        val yml = applicationYml()
        assertThat(yml.bind("atom.sal.due-auto-lead.scheduler-enabled", Boolean::class.javaObjectType).get()).isTrue()
        val cron = yml.bind("atom.sal.due-auto-lead.cron", String::class.java).get()
        assertThat(cron).isEqualTo(CODE_DEFAULT_CRON)
        val seoul = ZoneId.of("Asia/Seoul")
        val next = CronExpression.parse(cron).next(ZonedDateTime.of(LocalDateTime.of(2026, 12, 3, 9, 0), seoul))!!
        assertThat(next.toLocalDateTime()).isEqualTo(LocalDateTime.of(2026, 12, 4, 2, 30))
    }

    @Test
    @DisplayName("스케줄러 코드가 같은 속성을 읽는다: @Scheduled(cron=\${atom.sal.due-auto-lead.cron:…}, zone=Asia/Seoul) · @ConditionalOnProperty(scheduler-enabled)")
    fun schedulerReadsProperties() {
        val type = Class.forName("com.atomeng.erp.sal.adapter.in.batch.DueAutoLeadScheduler")
        val scheduled = type.getMethod("run").getAnnotation(Scheduled::class.java)
        assertThat(scheduled.cron).isEqualTo("\${atom.sal.due-auto-lead.cron:$CODE_DEFAULT_CRON}")
        assertThat(scheduled.zone).isEqualTo("Asia/Seoul")
        val cond = type.getAnnotation(ConditionalOnProperty::class.java)
        assertThat(cond.prefix).isEqualTo("atom.sal.due-auto-lead")
        assertThat(cond.name).containsExactly("scheduler-enabled")
        assertThat(cond.havingValue).isEqualTo("true")
        assertThat(cond.matchIfMissing).isTrue()
    }

    private companion object {
        const val CODE_DEFAULT_CRON = "0 30 2 * * *"

        fun applicationYml(): Binder {
            val yml: List<PropertySource<*>> = YamlPropertySourceLoader().load("application", ClassPathResource("application.yml"))
            val first = yml[0] // 첫 문서 = 기본(프로필 없음)
            // ${ATOM_SAL_DUE_AUTO_LEAD_SCHEDULER:true} 같은 자리는 기본값으로 푼다(시험 환경에 그 환경 변수가 없다)
            return Binder(ConfigurationPropertySources.from(first), PropertySourcesPlaceholdersResolver(listOf(first)))
        }
    }
}
