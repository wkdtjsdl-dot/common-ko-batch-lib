package com.idrsys.common.batch.core

import java.time.LocalDateTime

/**
 * 배치 작업 실행 컨텍스트
 *
 * 배치 작업 실행 시 필요한 파라미터 및 메타데이터를 포함합니다.
 *
 * @property params 실행 파라미터 (Map 형태로 유연한 구조 지원)
 * @property metadata 실행 메타데이터 (수동/스케줄 여부, 실행자, 재실행 여부 등)
 */
data class BatchJobContext(
    val params: Map<String, Any> = emptyMap(),
    val metadata: BatchJobMetadata = BatchJobMetadata()
) {
    /**
     * Type-safe parameter getter
     *
     * @param key 파라미터 key
     * @return 타입 캐스팅된 파라미터 값
     * @throws ClassCastException 타입이 일치하지 않는 경우
     * @throws NoSuchElementException key가 존재하지 않는 경우
     */
    inline fun <reified T> getParam(key: String): T {
        return params[key] as? T
            ?: throw NoSuchElementException("Parameter '$key' not found or type mismatch")
    }

    /**
     * Type-safe parameter getter with default value
     */
    inline fun <reified T> getParamOrDefault(key: String, defaultValue: T): T {
        return params[key] as? T ?: defaultValue
    }

    /**
     * Type-safe parameter getter (nullable)
     */
    inline fun <reified T> getParamOrNull(key: String): T? {
        return params[key] as? T
    }

    /**
     * Check if parameter exists
     */
    fun hasParam(key: String): Boolean {
        return params.containsKey(key)
    }

    /**
     * Require parameter to exist
     *
     * @throws IllegalArgumentException key가 존재하지 않는 경우
     */
    inline fun <reified T> requireParam(key: String): T {
        require(hasParam(key)) { "Required parameter '$key' is missing" }
        return getParam(key)
    }
}

/**
 * 배치 작업 실행 메타데이터
 *
 * @property isManualTrigger 수동 실행 여부 (true: 수동, false: 스케줄)
 * @property triggeredBy 실행자 ID (수동 실행 시 사용자 ID, 스케줄 실행 시 assignee)
 * @property originalRunId 재실행의 경우 원본 실행 ID (최초 실행 시 null)
 * @property executionTime 실행 시각
 */
data class BatchJobMetadata(
    val isManualTrigger: Boolean = false,
    val triggeredBy: String? = null,
    val originalRunId: Long? = null,
    val executionTime: LocalDateTime = LocalDateTime.now()
)
