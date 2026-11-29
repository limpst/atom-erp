package com.atomeng.common.core.pii

import com.fasterxml.jackson.core.JsonGenerator
import com.fasterxml.jackson.databind.AnnotationIntrospector
import com.fasterxml.jackson.databind.JsonSerializer
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializerProvider
import com.fasterxml.jackson.databind.introspect.Annotated
import com.fasterxml.jackson.databind.introspect.JacksonAnnotationIntrospector

/** PII 마스킹 규칙과 마스킹 전용 ObjectMapper. */
object PiiMasking {

    @JvmStatic
    fun mask(kind: Pii.Kind, value: Any?): String? {
        if (value == null) {
            return null
        }
        val s = value.toString()
        return when (kind) {
            Pii.Kind.PHONE -> maskPhone(s)
            Pii.Kind.EMAIL -> maskEmail(s)
            Pii.Kind.NAME -> maskName(s)
            Pii.Kind.RRN -> if (s.length <= 6) "******" else s.substring(0, 6) + "-*******"
            Pii.Kind.GENERIC -> "***"
        }
    }

    internal fun maskPhone(s: String): String {
        val digits = s.replace(NON_DIGIT, "")
        if (digits.length < 8) {
            return "***"
        }
        return digits.substring(0, 3) + "-****-" + digits.substring(digits.length - 4)
    }

    internal fun maskEmail(s: String): String {
        val at = s.indexOf('@')
        if (at <= 0) {
            return "***"
        }
        return s[0] + "***" + s.substring(at)
    }

    internal fun maskName(s: String): String {
        val cps = s.codePoints().toArray()
        if (cps.size <= 1) {
            return "*"
        }
        if (cps.size == 2) {
            return String(cps, 0, 1) + "*"
        }
        return String(cps, 0, 1) + "*".repeat(cps.size - 2) + String(cps, cps.size - 1, 1)
    }

    /** base 를 복사해 @Pii 속성을 가리는 매퍼를 만든다(모듈·설정 유지). */
    @JvmStatic
    fun maskingMapper(base: ObjectMapper): ObjectMapper {
        val m = base.copy()
        val existing = m.serializationConfig.annotationIntrospector
        m.setAnnotationIntrospector(AnnotationIntrospector.pair(PiiIntrospector(), existing))
        return m
    }

    private val NON_DIGIT = Regex("\\D")

    private class PiiIntrospector : JacksonAnnotationIntrospector() {
        override fun findSerializer(a: Annotated): Any? {
            val pii = a.getAnnotation(Pii::class.java)
            return if (pii == null) null else MaskingSerializer(pii.value)
        }

        private companion object {
            private const val serialVersionUID = 1L
        }
    }

    private class MaskingSerializer(private val kind: Pii.Kind) : JsonSerializer<Any?>() {
        override fun serialize(value: Any?, gen: JsonGenerator, sp: SerializerProvider) {
            gen.writeString(mask(kind, value))
        }
    }
}
