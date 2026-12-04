package com.atomeng.erp.fac.application.port

import com.atomeng.erp.fac.domain.register.RegisterModels.NormalizedAddress
import com.atomeng.erp.fac.domain.register.RegisterModels.Pnu
import com.atomeng.erp.fac.domain.register.RegisterModels.RegisterLookupResult
import java.util.Optional

/** 외부 공공 API 포트 (구현: adapter.out.external — ACL) */
class RegisterPorts private constructor() {

    interface AddressPort {
        /** 도로명/지번 → 정규화 + PNU. 결과 없음 = empty, 장애 = [ExternalUnavailable] */
        fun normalize(keyword: String?): Optional<NormalizedAddress>
    }

    interface BuildingRegisterPort {
        /** 장애·쿼터 초과 시 예외 대신 `available=false` 결과(수기 모드 진행) */
        fun lookup(pnu: Pnu): RegisterLookupResult
    }

    open class ExternalUnavailable(private val reason: String?, cause: Throwable?) : RuntimeException(reason, cause) {

        fun reason(): String? = reason

        private companion object {
            private const val serialVersionUID: Long = 1L
        }
    }
}
