package com.idrsys.common.batch.flow

import com.idrsys.common.batch.core.BatchJobContext
import com.idrsys.common.batch.model.JobExecStatistics
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.flow.Flow
import org.springframework.transaction.reactive.TransactionalOperator

/**
 * Flow 기반 배치 작업 실행자
 *
 * FlowBatchJobBuilder로 구성된 배치 작업을 실행하고,
 * 표준 흐름(로깅, 통계 변환 등)을 자동으로 처리합니다.
 *
 * ## 실행 흐름
 * 1. 시작 로깅 (작업명, manual trigger, params)
 * 2. reader(context) 호출 → Flow<T> 생성
 * 3. FlowBatchProcessor를 통한 배치 처리
 *    - Processor 있으면: T → R 변환
 *    - Processor 없으면: Identity (T == R 가정)
 * 4. 결과 로깅 (성공/스킵/오류 건수, 성공률, 소요시간)
 * 5. 통계 변환 (BatchResult → JobExecStatistics)
 *
 * ## Processor 처리
 * - processor가 설정된 경우: 각 항목을 변환
 * - processor가 null인 경우: identity 함수 사용 (T를 R로 캐스팅)
 *
 * @param T 입력 데이터 타입
 * @param R 출력 데이터 타입
 * @property chunkSize 청크 크기
 * @property skipOnError 오류 시 건너뛰기 여부
 * @property transactionalOperator 트랜잭션 관리자
 * @property retryPredicate 재시도 조건
 * @property reader 데이터 소스 생성 람다
 * @property processor 데이터 변환 람다 (선택적)
 * @property writer 청크 저장 람다
 *
 * @see FlowBatchDslBuilder
 * @see FlowBatchProcessor
 */
class FlowBatchJobExecutor<T, R>(
    private val chunkSize: Int,
    private val skipOnError: Boolean,
    private val transactionalOperator: TransactionalOperator?,
    private val retryPredicate: (Throwable, Long) -> Boolean,
    private val reader: suspend (BatchJobContext) -> Flow<T>,
    private val processor: (suspend (T, BatchJobContext) -> R?)?,
    private val writer: suspend (List<R>, BatchJobContext) -> Unit
) {

    private val log = KotlinLogging.logger {}

    /**
     * FlowBatchProcessor 인스턴스 (Lazy 초기화)
     *
     * Configuration 값을 기반으로 프로세서를 생성합니다.
     * 첫 execute() 호출 시 한 번만 초기화되며 이후 재사용됩니다.
     */
    private val flowProcessor by lazy {
        FlowBatchProcessor<T, R>(
            chunkSize = chunkSize,
            skipOnError = skipOnError,
            transactionalOperator = transactionalOperator,
            retryPredicate = retryPredicate
        )
    }

    /**
     * 배치 작업을 실행합니다
     *
     * ## 실행 단계
     * 1. 시작 로깅 (작업명, 수동/자동 실행, 파라미터)
     * 2. reader(context)로 데이터 소스 생성
     * 3. Processor 여부에 따라 배치 처리:
     *    - Processor 있음: reader → processor → writer
     *    - Processor 없음: reader → identity → writer
     * 4. 결과 로깅 (처리 건수, 스킵 건수, 오류 건수, 성공률, 소요시간)
     * 5. 통계 변환 및 반환
     *
     * @param context 배치 실행 컨텍스트 (파라미터, 메타데이터)
     * @return 배치 실행 통계
     * @throws Exception 배치 실행 중 발생한 예외
     */
    suspend fun execute(context: BatchJobContext): JobExecStatistics {
        // 1. 시작 로깅
        log.info { "========================================" }
        log.info { "배치 작업 시작" }
        if (context.metadata.isManualTrigger) {
            log.info { "수동 실행 by ${context.metadata.triggeredBy}" }
        }
        log.info { "파라미터: ${context.params}" }
        log.info { "========================================" }

        // 2. 데이터 소스 생성
        val dataSource = reader(context)

        // 3. 배치 처리 실행
        val result = if (processor != null) {
            // Processor 있음: T → R 변환
            flowProcessor.processBatch(
                reader = dataSource,
                processor = { item -> processor.invoke(item, context) },
                writer = { chunk -> writer(chunk, context) }
            )
        } else {
            // Processor 없음: Identity (T == R 가정)
            @Suppress("UNCHECKED_CAST")
            flowProcessor.processBatch(
                reader = dataSource,
                processor = { it as R },
                writer = { chunk -> writer(chunk, context) }
            )
        }

        // 4. 결과 로깅
        log.info { "========================================" }
        log.info { "배치 작업 완료:" }
        log.info { "- 처리 성공: ${result.processedCount}건" }
        if (result.skippedCount > 0) {
            log.info { "- 건너뛴 항목: ${result.skippedCount}건" }
        }
        if (result.errorCount > 0) {
            log.warn { "- 오류 발생: ${result.errorCount}건" }
        }
        log.info { "- 전체 시도: ${result.totalCount}건" }
        log.info { "- 성공률: ${String.format("%.2f", result.successRate * 100)}%" }
        log.info { "- 소요 시간: ${result.duration.toMillis()}ms" }
        log.info { "========================================" }

        // 5. 통계 변환 및 반환
        return JobExecStatistics(
            isSucc = true,
            readCount = result.totalCount,
            writeCount = result.processedCount,
            skipCount = result.skippedCount,
            failedCount = result.errorCount,
            exitMessage = buildExitMessage(result)
        )
    }

    /**
     * exitMessage를 생성합니다
     *
     * 배치 처리 결과를 요약한 메시지를 생성합니다.
     *
     * @param result 배치 처리 결과
     * @return 요약 메시지
     */
    private fun buildExitMessage(result: FlowBatchProcessor.BatchResult): String {
        return buildString {
            appendLine("처리 성공: ${result.processedCount}건")
            if (result.skippedCount > 0) {
                appendLine("건너뛴 항목: ${result.skippedCount}건")
            }
            if (result.errorCount > 0) {
                appendLine("오류 발생: ${result.errorCount}건")
            }
            appendLine("전체 시도: ${result.totalCount}건")
            appendLine("성공률: ${String.format("%.2f", result.successRate * 100)}%")
            appendLine("소요 시간: ${result.duration.toMillis()}ms")
        }.trim()
    }
}
