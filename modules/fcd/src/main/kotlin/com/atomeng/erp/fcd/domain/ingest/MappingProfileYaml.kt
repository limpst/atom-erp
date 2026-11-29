package com.atomeng.erp.fcd.domain.ingest

import com.atomeng.erp.fcd.domain.ingest.HeaderDetector.MappingProfile
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor

/**
 * 카드사 명세서 매핑 프로파일 YAML 로더 — Python 온보딩 도구(`fcd-onboard profile-from-header`,
 * `atomeng_aip.fraud.ingest.profile_yaml`)가 만든 파일을 그대로 읽는다(형식 [FORMAT]).
 * 키는 Python `MappingProfile` 필드명(snake_case), `profile_id` → [MappingProfile.profileCode].
 * `onboarding` 블록(신뢰도 · 미해결 목록)과 `encoding` · `delimiter` · `form_version` 은 무시한다.
 * SafeConstructor 로만 읽는다(임의 타입 생성 금지).
 */
class MappingProfileYaml private constructor() {

    class ProfileFormatException(m: String?) : RuntimeException(m) {
        private companion object {
            private const val serialVersionUID: Long = 1L
        }
    }

    companion object {
        const val FORMAT: String = "fcd-mapping-profile/v1"

        @JvmField
        internal val CANCEL_MODES: Set<String> = java.util.Set.of("NEGATIVE_AMOUNT", "SEPARATE_ROW_FLAG", "STATUS_COLUMN")

        @JvmField
        internal val KINDS: Set<String> = java.util.Set.of("APPROVAL", "PURCHASE", "BILLING")

        @JvmField
        internal val FILE_TYPES: Set<String> = java.util.Set.of("CSV", "XLSX")

        @JvmStatic
        @Throws(IOException::class)
        fun load(input: InputStream): MappingProfile = parse(String(input.readAllBytes(), StandardCharsets.UTF_8))

        @JvmStatic
        fun parse(yaml: String): MappingProfile {
            val doc: Any? = Yaml(SafeConstructor(LoaderOptions())).load<Any?>(yaml)
            if (doc !is Map<*, *>) {
                throw ProfileFormatException("프로파일 YAML 최상위가 매핑이 아님")
            }
            val d: Map<*, *> = doc
            if (FORMAT != str(d["format"])) {
                throw ProfileFormatException("지원하지 않는 프로파일 형식: " + d["format"])
            }
            for (k in java.util.List.of("profile_id", "card_company", "file_type", "kind", "name", "header_signature",
                "column_map")) {
                val v = d[k]
                if (v == null || "" == v || (v is List<*> && v.isEmpty()) || (v is Map<*, *> && v.isEmpty())) {
                    throw ProfileFormatException("필수 키 누락: $k")
                }
            }
            // Set.of(..).contains(null) 은 Java 에서도 NPE — 같은 동작
            val cancelMode = if (d.containsKey("cancel_mode")) str(d["cancel_mode"]) else "NEGATIVE_AMOUNT"
            if (!CANCEL_MODES.contains(cancelMode!!)) {
                throw ProfileFormatException("cancel_mode 값 오류: $cancelMode")
            }
            val kind = str(d["kind"])
            if (!KINDS.contains(kind!!)) {
                throw ProfileFormatException("kind 값 오류: $kind")
            }
            val fileType = str(d["file_type"])
            if (!FILE_TYPES.contains(fileType!!)) {
                throw ProfileFormatException("file_type 값 오류: $fileType")
            }
            val cmRaw = d["column_map"]
            if (cmRaw !is Map<*, *>) {
                throw ProfileFormatException("column_map 은 매핑이어야 함")
            }
            val columnMap: MutableMap<String?, String?> = LinkedHashMap()
            cmRaw.forEach { (k, v) -> columnMap[str(k)] = str(v) }
            val cancelValues: List<String> = if (d.containsKey("cancel_values") && d["cancel_values"] != null)
                strList(d["cancel_values"]) else java.util.List.of("취소", "승인취소", "매입취소")
            val partial: List<String> = if (d.containsKey("partial_cancel_values") && d["partial_cancel_values"] != null)
                strList(d["partial_cancel_values"]) else java.util.List.of("부분취소")
            val footer = if (d.containsKey("footer_stop_pattern")) str(d["footer_stop_pattern"]) else "합계|소계|총계"
            val active = !d.containsKey("active") || true == d["active"]
            // Java 원본은 YAML null 키도 그대로 담았다 — 같은 동작을 위해 형만 바꾼다(JVM 에서는 같은 LinkedHashMap)
            @Suppress("UNCHECKED_CAST")
            val cm = columnMap as Map<String, String?>
            // profile_id · card_company · name 은 위 필수 키 검사로 null 이 아님
            return MappingProfile(str(d["profile_id"])!!, str(d["card_company"])!!, fileType, kind, str(d["name"])!!,
                strList(d["header_signature"]), cm, str(d["date_format"]), cancelMode, cancelValues, partial,
                footer, active)
        }

        private fun str(o: Any?): String? = o?.toString()

        private fun strList(o: Any?): List<String> {
            if (o !is List<*>) {
                throw ProfileFormatException("목록이어야 함: $o")
            }
            val out: MutableList<String> = ArrayList(o.size)
            o.forEach { x -> out.add(x.toString()) }
            return java.util.List.copyOf(out)
        }
    }
}
