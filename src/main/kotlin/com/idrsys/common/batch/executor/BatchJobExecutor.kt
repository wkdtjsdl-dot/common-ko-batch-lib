package com.idrsys.common.batch.executor

import com.idrsys.common.batch.core.BatchJob
import com.idrsys.common.batch.core.BatchJobContext
import com.idrsys.common.batch.model.BatchRunCompletion
import com.idrsys.common.batch.model.BatchRunContext
import com.idrsys.common.batch.model.BatchRunStart
import com.idrsys.common.batch.model.BatchStatusCode
import io.github.oshai.kotlinlogging.KotlinLogging
import java.time.LocalDateTime

/**
 * 배치 작업 실행기
 *
 * jobId로 등록된 BatchJob을 찾아 실행하고 실행 결과를 BatchResultRecorder를 통해 기록합니다.
 *
 * ## 실행 흐름:
 * 1. 배치 실행 시작 기록 (recordStart)
 * 2. 배치 작업 실행 (job.execute)
 * 3. 배치 실행 결과 기록 (recordSuccess 또는 recordFailure)
 *
 * @property jobRegistry 등록된 배치 작업 맵 (jobId → BatchJob)
 * @property recorder 배치 실행 결과를 기록하는 전략 인터페이스
 */
class BatchJobExecutor(
    private val jobRegistry: Map<String, BatchJob>,
    private val recorder: BatchResultRecorder
) {
    private val log = KotlinLogging.logger {}

    companion object {
        private const val CREATOR = "batch-executor"
    }

    /**
     * jobId에 해당하는 배치 작업 실행 및 결과 기록
     *
     * @param batchJobId 배치 작업 정보 ID (DB의 batch_job_info.batch_job_id)
     * @param jobId 배치 작업 ID (Spring Bean 이름, @BatchJobComponent의 jobId)
     * @param context 배치 실행 컨텍스트 (파라미터 및 메타데이터)
     * @throws IllegalArgumentException jobId에 해당하는 작업이 없는 경우
     * @throws Exception 배치 실행 중 발생한 예외
     */
    suspend fun executeJob(
        batchJobId: Long,
        jobId: String,
        context: BatchJobContext = BatchJobContext()
    ) {
        val job = jobRegistry[jobId]
            ?: throw IllegalArgumentException("배치 작업을 찾을 수 없습니다: $jobId")

        val startTime = LocalDateTime.now()
        var runContext: BatchRunContext? = null

        log.info {
            if (context.metadata.isManualTrigger) {
                "수동 배치 실행 시작: jobId=$jobId, batchJobId=$batchJobId, triggeredBy=${context.metadata.triggeredBy}"
            } else {
                "스케줄 배치 실행 시작: jobId=$jobId, batchJobId=$batchJobId"
            }
        }

        // 0. 배치 실행 param 생성
        val jobParam = job.makeParam(context)
        val contextWithParam = context.copy(params = jobParam)

        try {
            // 1. 배치 실행 시작 기록
            runContext = recorder.recordStart(
                BatchRunStart(
                    batchJobId = batchJobId,
                    batchStatus = BatchStatusCode.RUN,
                    startTime = startTime,
                    executionParams = jobParam.ifEmpty { null },
                    creator = contextWithParam.metadata.triggeredBy ?: CREATOR
                )
            )
            log.debug { "[$jobId::$batchJobId] 배치 실행 시작 기록 완료: runId=${runContext.batchJobRunId}" }

            // 2. 배치 작업 실행 및 통계 수집
            val statistics = job.execute(contextWithParam)

            val endTime = LocalDateTime.now()

            // 처리 건수: JobExecStatistics의 writeCount 사용 (성공적으로 처리된 건수)
            // 0인 경우 null로 변환 (시스템 체크 배치 등)
            val processedCount = statistics.writeCount.takeIf { it > 0 }?.toInt()

            // 3. 배치 실행 성공 기록
            recorder.recordSuccess(
                context = runContext,
                completion = BatchRunCompletion(
                    batchStatus = BatchStatusCode.COMP,
                    endTime = endTime,
                    processedCount = processedCount,
                    resultMessage = statistics.exitMessage ?: "Success",
                    updater = contextWithParam.metadata.triggeredBy ?: CREATOR
                ),
                statistics = statistics
            )

            log.info { "[$jobId::$batchJobId] 배치 작업 실행 완료: runId=${runContext.batchJobRunId}" }

        } catch (e: Exception) {
            log.error(e) { "배치 작업 실행 실패: jobId=$jobId, runId=${runContext?.batchJobRunId}" }

            // 4. 배치 실행 실패 기록 (runContext가 있는 경우에만)
            if (runContext != null) {
                try {
                    recorder.recordFailure(
                        context = runContext,
                        completion = BatchRunCompletion(
                            batchStatus = BatchStatusCode.FAIL,
                            endTime = LocalDateTime.now(),
                            processedCount = null,
                            resultMessage = getExceptionStackTrace(e),
                            updater = contextWithParam.metadata.triggeredBy ?: CREATOR
                        ),
                        error = e
                    )
                } catch (recordException: Exception) {
                    log.error(recordException) {
                        "[$jobId::$batchJobId] 배치 실행 실패 기록 중 오류 발생: runId=${runContext.batchJobRunId}"
                    }
                }
            }

            throw e
        }
    }

    /**
     * 예외 정보를 간결하게 추출
     * 예외 타입, 메시지, 발생 위치, Root Cause, 주요 스택 트레이스(상위 5개)만 포함
     */
    private fun getExceptionStackTrace(e: Exception): String {
        val sb = StringBuilder()

        // 1. 예외 타입 및 메시지
        sb.appendLine("Exception: ${e.javaClass.simpleName}")
        sb.appendLine("Message: ${e.message ?: "No message"}")

        // 2. 발생 위치 (첫 번째 스택 프레임)
        val firstFrame = e.stackTrace.firstOrNull()
        if (firstFrame != null) {
            sb.appendLine("Location: ${firstFrame.className}.${firstFrame.methodName}(${firstFrame.fileName}:${firstFrame.lineNumber})")
        }

        // 3. Root Cause 추적
        var rootCause = e.cause
        if (rootCause != null) {
            sb.appendLine("\nRoot Cause: ${rootCause.javaClass.simpleName}")
            sb.appendLine("Root Message: ${rootCause.message ?: "No message"}")

            val rootFrame = rootCause.stackTrace.firstOrNull()
            if (rootFrame != null) {
                sb.appendLine("Root Location: ${rootFrame.className}.${rootFrame.methodName}(${rootFrame.fileName}:${rootFrame.lineNumber})")
            }
        }

        // 4. 주요 스택 트레이스 (상위 5개)
        sb.appendLine("\nStack Trace (top 5):")
        e.stackTrace.take(5).forEach { frame ->
            sb.appendLine("  at ${frame.className}.${frame.methodName}(${frame.fileName}:${frame.lineNumber})")
        }

        return sb.toString()
    }

    /**
     * 등록된 모든 배치 작업 ID 조회
     */
    fun getRegisteredJobIds(): Set<String> = jobRegistry.keys
}
