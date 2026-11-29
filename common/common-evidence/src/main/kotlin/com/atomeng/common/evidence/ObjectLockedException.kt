package com.atomeng.common.evidence

/** WORM(Object Lock) 보호 객체를 덮어쓰거나 삭제하려 할 때 (MinIO "Object is WORM protected" 대응) */
open class ObjectLockedException(bucket: String?, key: String?) :
    RuntimeException("Object is WORM protected: $bucket/$key") {

    private companion object {
        private const val serialVersionUID = 1L
    }
}
