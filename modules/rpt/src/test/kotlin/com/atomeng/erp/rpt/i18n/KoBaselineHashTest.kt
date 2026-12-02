package com.atomeng.erp.rpt.i18n

import com.atomeng.common.core.util.Hashing
import com.atomeng.erp.rpt.domain.hwpx.HwpxBinder
import com.atomeng.erp.rpt.domain.hwpx.HwpxPackage
import com.atomeng.erp.rpt.domain.hwpx.RenderModel
import java.util.Base64
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * 다국어 도입(2026-12-03) 전 한국어 HWPX 바이트 고정. 바인딩 코드 · ko 템플릿은 9d35b05 와 같고, 해시는 그 상태에서 잰 값이다.
 * 한국어 템플릿 · 바인더 · 모델 값이 한 바이트라도 바뀌면 실패한다.
 */
class KoBaselineHashTest {

    @Test
    @DisplayName("i18n: 한국어 템플릿(RT_COMMON 2026.1.0) 바인딩 결과는 다국어 도입 전과 바이트 단위로 같다")
    fun koHwpxBytesUnchanged() {
        // zip(deflate) 바이트는 JDK · zlib 판에 따라 달라질 수 있어, 엔트리 이름 · 순서 · 풀린 내용 바이트를 잰다
        val pkg = HwpxBinder.bind(HwpxPackage.fromClasspath(KO_TEMPLATE), model())
        val all = java.io.ByteArrayOutputStream()
        for (e in pkg.entries().entries) {
            all.write(e.key.toByteArray(Charsets.UTF_8))
            all.write(0)
            all.write(e.value)
            all.write(0)
        }
        assertThat(Hashing.sha256Hex(all.toByteArray())).isEqualTo(KO_SHA256)
    }

    companion object {
        const val KO_TEMPLATE: String = "classpath:rpt/templates/RT_COMMON/2026.1.0"

        /** 다국어 도입 때 잰 값 — 이 값을 만드는 HwpxBinder · HwpxPackage · RunNormalizer · ko 템플릿은 9d35b05 와 git diff 0 */
        const val KO_SHA256: String = "ad588b815b4658c577567a515f738a158d7297654319304668a4d676fa76867f"

        /** 1×1 PNG(고정 바이트) */
        private val PNG: ByteArray = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==")

        @JvmStatic
        fun model(): RenderModel {
            val ids = (1..4).map { UUID.fromString("0192e000-0000-7000-8000-00000000010$it") }
            return RenderModel(
                mapOf("report.title" to "합성 사옥 정밀안전점검 보고서 <&>", "report.typeName" to "정밀안전점검",
                    "report.revNo" to "1", "facility.name" to "합성 사옥", "inspection.date" to "2026-09-30",
                    "grade.computed" to "C", "grade.final" to "미확정", "grade.weightedScore" to "2.85"),
                mapOf("ruleRows" to listOf(
                    mapOf("kind" to "COND_RATING", "version" to "BLD_RC@2026.1", "effectiveFrom" to "2026-01-01"),
                    mapOf("kind" to "GRADE_BAND", "version" to "BLD_RC@2026.1", "effectiveFrom" to "2026-01-01"))),
                listOf(
                    RenderModel.Section("ch1.overview", "1. 개요", listOf(RenderModel.Block(ids[0], "PARAGRAPH",
                        "합성 사옥 정밀안전점검 — 결함 2건.", listOf(), listOf(), null))),
                    RenderModel.Section("ch4.quantities", "4. 결함물량표", listOf(RenderModel.Block(ids[1], "TABLE", null,
                        listOf("동", "층", "부재", "결함", "개소", "길이(m)", "면적(m²)"),
                        listOf(listOf("B01", "1F", "COLUMN", "CRACK", "1", "1.20", "0.00"),
                            listOf("B01", "2F", "BEAM", "SPALL", "1", "0.00", "0.40")), null))),
                    RenderModel.Section("ch5.drawings", "5. 외관조사망도", listOf(RenderModel.Block(ids[2], "IMAGE",
                        "B01 1F 외관조사망도 — 결함 1건", listOf(), listOf(), "png1"))),
                    RenderModel.Section("ch7.opinion", "7. 종합 의견", listOf(RenderModel.Block(ids[3], "PARAGRAPH",
                        "결함 2건을 조사하였으며 상태평가 결과는 위 표와 같다.", listOf(), listOf(), null)))),
                mapOf("png1" to RenderModel.Image("png1", PNG, 1, 1)))
        }
    }
}
