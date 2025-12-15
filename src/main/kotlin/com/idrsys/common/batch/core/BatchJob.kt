package com.idrsys.common.batch.core

import com.idrsys.common.batch.model.JobExecStatistics

/**
 * 배치 작업 인터페이스
 *
 * 각 배치 작업은 이 인터페이스를 구현하고 @BatchJobComponent(jobId = "...")로 등록합니다.
 *
 * @see BatchJobComponent
 */
interface BatchJob {
    fun makeParam(context: BatchJobContext): Map<String, Any> = emptyMap()

    /**
     * 배치 작업 실행
     *
     * @param context 실행 컨텍스트 (파라미터 및 메타데이터)
     * @return 배치 실행 통계 (성공 여부, 처리 건수 등)
     */
    suspend fun execute(context: BatchJobContext = BatchJobContext()): JobExecStatistics
}
