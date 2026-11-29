package com.atomeng.common.evidence

/** MinIO 버킷 (설계 11.1) */
object Buckets {
    const val FIELD_ORIGINAL = "field-original"
    const val FIELD_DERIVED = "field-derived"
    const val DRAWINGS = "drawings"
    const val REPORTS = "reports"
    const val AI_DATASETS = "ai-datasets"
    const val TEMP_UPLOAD = "temp-upload"

    /** Object Lock(Compliance/Governance) 대상 */
    @JvmField
    val WORM: Set<String> = java.util.Set.of(FIELD_ORIGINAL, DRAWINGS, REPORTS)
}
