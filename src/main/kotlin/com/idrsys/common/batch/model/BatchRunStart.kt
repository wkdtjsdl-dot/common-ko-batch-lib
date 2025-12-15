package com.idrsys.common.batch.model

import java.time.LocalDateTime

/**
 * 배치 실행 시작 정보
 *
 * recordStart() 호출 시 전달하는 파라미터입니다.
 * 배치 작업 시작을 기록하기 위한 메타데이터를 포함합니다.
 *
 * @property batchJobId 배치 작업 ID
 * @property batchStatus 배치 상태 (일반적으로 BatchStatusCode.RUN)
 * @property startTime 실행 시작 시각
 * @property executionParams 실행 파라미터 (선택적)
 * @property creator 생성자 (실행 트리거 주체)
 */
data class BatchRunStart(
    val batchJobId: Long,
    val batchStatus: BatchStatusCode,
    val startTime: LocalDateTime,
    val executionParams: Map<String, Any>?,
    val creator: String
)
