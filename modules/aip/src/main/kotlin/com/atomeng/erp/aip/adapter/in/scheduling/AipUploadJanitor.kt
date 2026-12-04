package com.atomeng.erp.aip.adapter.`in`.scheduling

import com.atomeng.erp.aip.application.DroneVideoUploadService
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/**
 * 드론 영상 이어 올리기(V0074) — 만료된 업로드 세션 정리(임시 청크 삭제). FLD 사진 정리(FldUploadJanitor)와 같은 방식.
 * atom.aip.drone.upload.cleanup.enabled=false 면 끈다.
 */
@Component
@ConditionalOnProperty(prefix = "atom.aip.drone.upload.cleanup", name = ["enabled"], havingValue = "true",
    matchIfMissing = true)
internal class AipUploadJanitor(private val uploads: DroneVideoUploadService) {

    @Scheduled(initialDelayString = "\${atom.aip.drone.upload.cleanup.initial-delay:7m}",
        fixedDelayString = "\${atom.aip.drone.upload.cleanup.interval:1h}")
    fun expire() {
        try {
            uploads.expireSessions()
        } catch (e: RuntimeException) {
            log.warn("aip 드론 영상 업로드 세션 정리 오류: {}", e.toString())
        }
    }

    private companion object {
        val log = LoggerFactory.getLogger(AipUploadJanitor::class.java)
    }
}
