package com.idrsys.common.batch.executor

import com.idrsys.common.batch.model.BatchRunCompletion
import com.idrsys.common.batch.model.BatchRunContext
import com.idrsys.common.batch.model.BatchRunStart
import com.idrsys.common.batch.model.JobExecStatistics

/**
 * 배치 실행 결과 기록 인터페이스
 *
 * 배치 작업의 실행 시작, 성공, 실패를 외부 시스템에 기록하는 전략 인터페이스입니다.
 * 구현체에 따라 다양한 방식으로 결과를 기록할 수 있습니다:
 * - 원격 서비스 (HTTP/gRPC)
 * - 로컬 데이터베이스
 * - 메시지 큐
 * - 로그 파일
 * - No-op (테스트 또는 간단한 배치 작업)
 *
 * 모든 메서드는 suspend function으로 정의되어 reactive/non-blocking 구현을 지원합니다.
 *
 * ## 사용 예시
 * ```kotlin
 * class MyBatchResultRecorder(
 *     private val apiClient: BatchApiClient
 * ) : BatchResultRecorder {
 *
 *     override suspend fun recordStart(start: BatchRunStart): BatchRunContext {
 *         val response = apiClient.registerStart(start)
 *         return BatchRunContext(
 *             batchJobRunId = response.runId,
 *             batchJobId = start.batchJobId,
 *             startTime = start.startTime
 *         )
 *     }
 *
 *     override suspend fun recordSuccess(
 *         context: BatchRunContext,
 *         completion: BatchRunCompletion,
 *         statistics: JobExecStatistics
 *     ) {
 *         apiClient.registerCompletion(context.batchJobRunId, completion)
 *     }
 *
 *     override suspend fun recordFailure(
 *         context: BatchRunContext?,
 *         completion: BatchRunCompletion,
 *         error: Throwable
 *     ) {
 *         if (context != null) {
 *             apiClient.registerFailure(context.batchJobRunId, completion, error)
 *         }
 *     }
 * }
 * ```
 */
interface BatchResultRecorder {

    /**
     * 배치 실행 시작을 기록합니다
     *
     * 배치 작업이 시작될 때 호출되며, 실행 ID를 생성하고 시작 정보를 기록합니다.
     * 반환된 BatchRunContext는 이후 recordSuccess() 또는 recordFailure() 호출 시 사용됩니다.
     *
     * @param start 배치 실행 시작 정보
     * @return 배치 실행 컨텍스트 (batchJobRunId 포함)
     */
    suspend fun recordStart(start: BatchRunStart): BatchRunContext

    /**
     * 배치 실행 성공을 기록합니다
     *
     * 배치 작업이 성공적으로 완료되었을 때 호출됩니다.
     * 처리 건수, 결과 메시지 등의 정보를 기록합니다.
     *
     * @param context 배치 실행 컨텍스트 (recordStart()에서 반환된 값)
     * @param completion 배치 완료 정보
     * @param statistics 배치 실행 통계
     */
    suspend fun recordSuccess(
        context: BatchRunContext,
        completion: BatchRunCompletion,
        statistics: JobExecStatistics
    )

    /**
     * 배치 실행 실패를 기록합니다
     *
     * 배치 작업이 실패했을 때 호출됩니다.
     * 에러 정보와 스택트레이스를 포함한 실패 정보를 기록합니다.
     *
     * @param context 배치 실행 컨텍스트 (recordStart()에서 반환된 값, null 가능)
     * @param completion 배치 완료 정보 (실패 상태 포함)
     * @param error 발생한 예외
     */
    suspend fun recordFailure(
        context: BatchRunContext?,
        completion: BatchRunCompletion,
        error: Throwable
    )
}
