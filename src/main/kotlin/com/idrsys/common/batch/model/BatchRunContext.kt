package com.idrsys.common.batch.model

import java.time.LocalDateTime

/**
 * 배치 실행 컨텍스트
 *
 * recordStart() 호출 시 반환되며, 배치 실행 ID와 시작 시간을 포함합니다.
 * recordSuccess() 및 recordFailure() 호출 시 이 컨텍스트를 전달해야 합니다.
 *
 * @property batchJobRunId 배치 실행 ID (DB에서 생성된 고유 ID)
 * @property batchJobId 배치 작업 ID
 * @property startTime 실행 시작 시각
 */
data class BatchRunContext(
    val batchJobRunId: Long,
    val batchJobId: Long,
    val startTime: LocalDateTime
)
