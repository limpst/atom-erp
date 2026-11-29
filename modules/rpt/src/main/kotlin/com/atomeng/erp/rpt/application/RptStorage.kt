package com.atomeng.erp.rpt.application

import com.atomeng.common.core.util.Hashing
import com.atomeng.common.evidence.Buckets
import com.atomeng.common.evidence.ObjectStorage
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.UncheckedIOException
import org.springframework.stereotype.Component

/**
 * RPT 객체 저장 (설계 06 B8 MinIO 버킷 → 이번 단계 common-evidence ObjectStorage, 로컬은 파일시스템 WORM 모사).
 * rpt-snapshots(동결 JSON) · rpt-renders(HWPX · PDF · DXF · PNG · anchors.json, 덮어쓰기 가능) ·
 * reports(발행본, WORM — Object Lock 모사: 덮어쓰기 · 삭제 불가, TC-RPT-007).
 */
@Component
class RptStorage(private val storage: ObjectStorage) {

    fun put(bucket: String, key: String, bytes: ByteArray, contentType: String) {
        storage.put(bucket, key, ByteArrayInputStream(bytes), contentType)
    }

    /** WORM 버킷 쓰기 — 같은 키 · 같은 내용이 이미 있으면 통과(재시도 멱등), 다르면 ObjectLockedException */
    fun putWorm(key: String, bytes: ByteArray, contentType: String) {
        if (storage.exists(PUBLISHED, key) && Hashing.sha256Hex(get(PUBLISHED, key)) == Hashing.sha256Hex(bytes)) {
            return
        }
        storage.put(PUBLISHED, key, ByteArrayInputStream(bytes), contentType)
    }

    fun get(bucket: String, key: String?): ByteArray {
        try {
            storage.get(bucket, key!!).use { input -> return input.readAllBytes() }
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
    }

    fun exists(bucket: String, key: String): Boolean = storage.exists(bucket, key)

    fun delete(bucket: String, key: String) {
        storage.delete(bucket, key)
    }

    companion object {
        const val SNAPSHOTS = "rpt-snapshots"
        const val RENDERS = "rpt-renders"
        const val PUBLISHED: String = Buckets.REPORTS
    }
}
