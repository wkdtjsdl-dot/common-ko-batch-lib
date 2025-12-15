package com.idrsys.common.batch.recorder

import com.idrsys.common.batch.executor.BatchResultRecorder
import com.idrsys.common.batch.model.BatchRunCompletion
import com.idrsys.common.batch.model.BatchRunContext
import com.idrsys.common.batch.model.BatchRunStart
import com.idrsys.common.batch.model.JobExecStatistics
import io.github.oshai.kotlinlogging.KotlinLogging

/**
 * No-op 배치 결과 기록 구현체
 *
 * 배치 실행 이벤트를 로그로만 출력하고 실제로 저장하지 않는 기본 구현입니다.
 *
 * ## 사용 시나리오:
 * - 테스트 환경
 * - 개발 환경
 * - 배치 결과 추적이 필요 없는 간단한 작업
 *
 * BatchResultRecorder가 구성되지 않은 경우 auto-configuration에 의해 자동으로 사용됩니다.
 */
class NoOpBatchResultRecorder : BatchResultRecorder {

    private val log = KotlinLogging.logger {}

    override suspend fun recordStart(start: BatchRunStart): BatchRunContext {
        log.info {
            "Batch execution started: " +
                    "jobId=${start.batchJobId}, " +
                    "status=${start.batchStatus.code}, " +
                    "creator=${start.creator}"
        }

        // Generate synthetic run ID (timestamp-based)
        return BatchRunContext(
            batchJobRunId = System.currentTimeMillis(),
            batchJobId = start.batchJobId,
            startTime = start.startTime
        )
    }

    override suspend fun recordSuccess(
        context: BatchRunContext,
        completion: BatchRunCompletion,
        statistics: JobExecStatistics
    ) {
        log.info {
            "Batch execution completed: " +
                    "runId=${context.batchJobRunId}, " +
                    "status=${completion.batchStatus.code}, " +
                    "processed=${completion.processedCount}, " +
                    "writeCount=${statistics.writeCount}"
        }
    }

    override suspend fun recordFailure(
        context: BatchRunContext?,
        completion: BatchRunCompletion,
        error: Throwable
    ) {
        log.error(error) {
            "Batch execution failed: " +
                    "runId=${context?.batchJobRunId}, " +
                    "status=${completion.batchStatus.code}, " +
                    "message=${error.message}"
        }
    }
}
