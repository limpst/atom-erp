package com.atomeng.erp.fac.domain.register

import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.trimJava
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Optional

/**
 * 외부 공공 API(도로명주소·건축HUB 건축물대장)를 번역한 내부 값 객체 (02-IMPL Step 3 ACL).
 * 외부 필드명(mainPurpsCdNm 등)은 이 경계 밖으로 나가지 않는다.
 */
class RegisterModels private constructor() {

    /** PNU 19자리 = 법정동코드 10 + 필지구분 1(1 일반, 2 산 ⚠️ 확인 필요) + 본번 4 + 부번 4 */
    @JvmRecord
    data class Pnu(val value: String?) {
        init {
            if (value == null || !PNU_FORMAT.matches(value)) {
                throw IllegalArgumentException("PNU 19자리 숫자 필요: $value")
            }
        }

        fun sigunguCd(): String = value!!.substring(0, 5)
        fun bjdongCd(): String = value!!.substring(5, 10)

        /** 건축HUB platGbCd: 0 대지, 1 산 (⚠️ 명세 확인 필요) */
        fun platGbCd(): String = if (value!![10] == '2') "1" else "0"
        fun bun(): String = value!!.substring(11, 15)
        fun ji(): String = value!!.substring(15, 19)

        companion object {
            private val PNU_FORMAT = Regex("^\\d{19}$")

            @JvmStatic
            fun of(admCd: String?, mountain: Boolean, mainNo: String?, subNo: String?): Pnu =
                Pnu(admCd + (if (mountain) "2" else "1") + pad4(mainNo) + pad4(subNo))

            private fun pad4(n: String?): String {
                val d = if (n == null || n.isBlankJava()) "0" else n.trimJava()
                return "0".repeat(maxOf(0, 4 - d.length)) + d
            }
        }
    }

    @JvmRecord
    data class NormalizedAddress(
        val roadAddress: String?,
        val jibunAddress: String?,
        val admCd: String?,
        val pnu: Pnu?,
        val buildingName: String?,
    )

    /** 표제부 1건 = building 1건 후보 */
    @JvmRecord
    data class BuildingCandidate(
        val mgmBldrgstPk: String?,
        val buildingName: String?,
        val dongName: String?,
        val mainPurposeCd: String?,
        val mainPurposeNm: String?,
        val structureCd: String?,
        val structureNm: String?,
        val grossFloorArea: BigDecimal?,
        val floorsAbove: Short?,
        val floorsBelow: Short?,
        val approvalDate: LocalDate?,
        val snapshotJson: String?,
    )

    /**
     * @param available     false = 장애·쿼터·미설정 → 수기 모드(TC-FAC-002)
     * @param failureReason TIMEOUT, HTTP_5XX, QUOTA_EXCEEDED, NOT_CONFIGURED, API_ERROR …
     */
    @JvmRecord
    data class RegisterLookupResult(
        val available: Boolean,
        val pnu: Pnu?,
        val siteName: String?,
        val titles: List<BuildingCandidate>,
        val floorOutlineCount: Int,
        val failureReason: String?,
    ) {
        /** 동 선택: 관리번호 → 동명 → 단일 표제부 */
        fun pick(mgmBldrgstPk: String?, dongName: String?): Optional<BuildingCandidate> {
            if (mgmBldrgstPk != null) {
                return titles.stream().filter { t -> mgmBldrgstPk == t.mgmBldrgstPk }.findFirst()
            }
            if (dongName != null && !dongName.isBlankJava()) {
                return titles.stream().filter { t -> dongName == t.dongName }.findFirst()
            }
            return if (titles.size == 1) Optional.of(titles[0]) else Optional.empty()
        }

        companion object {
            @JvmStatic
            fun unavailable(pnu: Pnu?, reason: String?): RegisterLookupResult =
                RegisterLookupResult(false, pnu, null, listOf(), 0, reason)
        }
    }
}
