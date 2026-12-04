package com.atomeng.erp.qar.application

import com.atomeng.common.core.text.isBlankJava
import java.time.Duration
import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * atom.qar.* —
 * ai.baseUrl 이 비어 있으면 AI 검토 비활성(제출 후 AI 단계 즉시 스킵, "AI 미수행" 배지),
 * ai.deadline = 작업 마감(요청 + 10분, NFR-QAR-02), ai.httpTimeout = vLLM 호출 읽기 타임아웃,
 * ai.autoStart = 제출 직후 AI_START(AUTO) 자동 실행, worker.enabled = 작업 · 타임아웃 스케줄러.
 *
 * Kotlin 전환: Java record 의 compact constructor(바인딩 값 정규화)는 Kotlin record 로 옮길 수 없어(canonical 생성자 값 변경 불가)
 * 생성자 바인딩 클래스로 옮겼다. 접근자 이름(ai() · worker() · model() …)은 @get:JvmName 으로 Java record 와 같게 둔다.
 */
@ConfigurationProperties(prefix = "atom.qar")
class QarProperties(ai: Ai?, worker: Worker?) {

    @get:JvmName("ai")
    val ai: Ai = ai ?: Ai(null, null, null, null, null)

    @get:JvmName("worker")
    val worker: Worker = worker ?: Worker(null, null)

    class Ai(baseUrl: String?, model: String?, deadline: Duration?, httpTimeout: Duration?, autoStart: Boolean?) {

        @get:JvmName("baseUrl")
        val baseUrl: String? = baseUrl

        @get:JvmName("model")
        val model: String = if (model == null || model.isBlankJava()) "atom-qar-review" else model

        @get:JvmName("deadline")
        val deadline: Duration = deadline ?: Duration.ofMinutes(10)

        @get:JvmName("httpTimeout")
        val httpTimeout: Duration = httpTimeout ?: Duration.ofMinutes(9)

        @get:JvmName("autoStart")
        val autoStart: Boolean = autoStart == null || autoStart

        fun enabled(): Boolean = baseUrl != null && !baseUrl.isBlankJava()
    }

    class Worker(enabled: Boolean?, pollInterval: Duration?) {

        @get:JvmName("enabled")
        val enabled: Boolean = enabled == null || enabled

        @get:JvmName("pollInterval")
        val pollInterval: Duration = pollInterval ?: Duration.ofSeconds(5)
    }
}
