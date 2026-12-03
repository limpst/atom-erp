package com.atomeng.erp.hrq.adapter.`in`.batch

import com.atomeng.erp.hrq.application.DisabilityProfileService
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component

/**
 * 기동 때 1회: V0071 전 평문 장애 정도 행을 암호화하고, 활성 키가 아닌 버전 행을 다시 감싼다(키 회전, BR-HRQ-010).
 * 끄기: `atom.hrq.pii.migrate-on-start=false`(키 회전을 따로 돌릴 때).
 */
@Component
@ConditionalOnProperty(prefix = "atom.hrq.pii", name = ["migrate-on-start"], havingValue = "true", matchIfMissing = true)
internal class DisabilityPiiMigrationRunner(private val profiles: DisabilityProfileService) : ApplicationRunner {

    override fun run(args: ApplicationArguments) {
        profiles.encryptLegacyAndRotate()
    }
}
