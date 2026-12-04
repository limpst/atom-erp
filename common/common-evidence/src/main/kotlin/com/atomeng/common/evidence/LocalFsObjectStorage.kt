package com.atomeng.common.evidence

import java.io.IOException
import java.io.InputStream
import java.io.UncheckedIOException
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.Clock
import java.time.Duration
import java.util.regex.Pattern

/**
 * 로컬 파일시스템 어댑터 — 테스트·개발 PC 용 (MinIO 대체). {root}/{bucket}/{key} 에 저장.
 * WORM 버킷은 기존 키 덮어쓰기·삭제를 거부해 Object Lock 을 모사한다.
 */
open class LocalFsObjectStorage(root: Path, wormBuckets: Set<String>, private val clock: Clock) : ObjectStorage {

    private val root: Path = root.toAbsolutePath().normalize()
    private val wormBuckets: Set<String> = java.util.Set.copyOf(wormBuckets)

    override fun presignPut(bucket: String, key: String, ttl: Duration): ObjectStorage.PresignedUpload {
        val exp = clock.instant().plus(ttl)
        // 로컬 어댑터의 "서명 URL" 은 위치 표시용(local://). 실제 PUT 은 put() 으로 모사한다.
        val url = URI.create(
            "local://" + bucket + "/" + URLEncoder.encode(key, StandardCharsets.UTF_8) +
                "?expires=" + exp.epochSecond,
        )
        return ObjectStorage.PresignedUpload(url, exp)
    }

    override fun put(bucket: String, key: String, content: InputStream, contentType: String?) {
        val p = path(bucket, key)
        try {
            Files.createDirectories(p.parent)
            if (wormBuckets.contains(bucket)) {
                if (Files.exists(p)) {
                    throw ObjectLockedException(bucket, key)
                }
                Files.copy(content, p)
            } else {
                Files.copy(content, p, StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (e: FileAlreadyExistsException) {
            throw ObjectLockedException(bucket, key)
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
    }

    override fun get(bucket: String, key: String): InputStream {
        try {
            return Files.newInputStream(path(bucket, key))
        } catch (e: NoSuchFileException) {
            throw IllegalArgumentException("object not found: $bucket/$key", e)
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
    }

    override fun exists(bucket: String, key: String): Boolean = Files.isRegularFile(path(bucket, key))

    override fun size(bucket: String, key: String): Long {
        try {
            return Files.size(path(bucket, key))
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
    }

    override fun copy(srcBucket: String, srcKey: String, dstBucket: String, dstKey: String) {
        try {
            get(srcBucket, srcKey).use { input -> put(dstBucket, dstKey, input, null) }
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
    }

    override fun delete(bucket: String, key: String) {
        if (wormBuckets.contains(bucket) && exists(bucket, key)) {
            throw ObjectLockedException(bucket, key)
        }
        try {
            Files.deleteIfExists(path(bucket, key))
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
    }

    private fun path(bucket: String, key: String): Path {
        if (!SAFE_KEY.matcher(bucket).matches() || !SAFE_KEY.matcher(key).matches() || key.contains("..")) {
            throw IllegalArgumentException("unsafe bucket/key: $bucket/$key")
        }
        val p = root.resolve(bucket).resolve(key).normalize()
        if (!p.startsWith(root)) {
            throw IllegalArgumentException("path traversal: $key")
        }
        return p
    }

    private companion object {
        val SAFE_KEY: Pattern = Pattern.compile("^[A-Za-z0-9._\\-/]+$")
    }
}
