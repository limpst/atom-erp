package com.atomeng.erp.policy

import com.atomeng.erp.core.application.AttachmentService
import com.atomeng.erp.fld.application.FldProperties
import java.time.Duration
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.boot.context.properties.bind.Binder
import org.springframework.boot.context.properties.source.ConfigurationPropertySources
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource
import org.springframework.boot.env.YamlPropertySourceLoader
import org.springframework.core.env.PropertySource
import org.springframework.core.io.ClassPathResource

/** 보안 검토 FLD-02b — 업로드 수치 한도 확정값(50MB · 세션 20 · 7일 · 첨부 50MB)과 설정 재정의 */
class FldUploadLimitsPolicyTest {

    @Test
    @DisplayName("FLD-02b: 확정 기본값 — 사진 50MB · 사용자당 열린 세션 20 · 세션 7일 · 첨부 50MB (코드 기본값 = application.yml)")
    fun defaultsAreFinal() {
        val code: FldProperties.Upload = FldProperties(null, null, null).upload()
        assertThat(code.maxFileBytes()).isEqualTo(MB50)
        assertThat(code.maxOpenSessionsPerUser()).isEqualTo(20)
        assertThat(code.sessionTtl()).isEqualTo(Duration.ofDays(7))
        assertThat(code.maxChunkBytes()).isEqualTo(5 * 1024 * 1024)
        assertThat(AttachmentService.DEFAULT_MAX_BYTES).isEqualTo(MB50)

        val yml = applicationYml()
        val fromYml: FldProperties.Upload = yml.bind("atom.fld", FldProperties::class.java).get().upload()
        assertThat(fromYml).isEqualTo(code)
        // Java Long.class(박싱 형) = javaObjectType
        assertThat(yml.bind("atom.attachment.max-bytes", Long::class.javaObjectType).get())
            .isEqualTo(AttachmentService.DEFAULT_MAX_BYTES)
    }

    @Test
    @DisplayName("FLD-02b: 수치는 설정(atom.fld.upload.* · atom.attachment.max-bytes)으로 재정의 가능")
    fun overridable() {
        val b = Binder(
            MapConfigurationPropertySource(
                java.util.Map.of(
                    "atom.fld.upload.max-file-bytes", "104857600",
                    "atom.fld.upload.max-open-sessions-per-user", "5",
                    "atom.fld.upload.session-ttl", "3d",
                    "atom.attachment.max-bytes", "10485760",
                ),
            ),
        )
        val u: FldProperties.Upload = b.bind("atom.fld", FldProperties::class.java).get().upload()
        assertThat(u.maxFileBytes()).isEqualTo(100L * 1024 * 1024)
        assertThat(u.maxOpenSessionsPerUser()).isEqualTo(5)
        assertThat(u.sessionTtl()).isEqualTo(Duration.ofDays(3))
        assertThat(u.maxChunkBytes()).isEqualTo(FldProperties.Upload.DEFAULT_MAX_CHUNK_BYTES) // 지정 안 한 값은 기본
        assertThat(b.bind("atom.attachment.max-bytes", Long::class.javaObjectType).get()).isEqualTo(10L * 1024 * 1024)
    }

    companion object {
        private const val MB50 = 50L * 1024 * 1024

        private fun applicationYml(): Binder {
            val yml: List<PropertySource<*>> = YamlPropertySourceLoader().load(
                "application",
                ClassPathResource("application.yml"),
            )
            return Binder(ConfigurationPropertySources.from(yml[0])) // 첫 문서 = 기본(프로필 없음)
        }
    }
}
