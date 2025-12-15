package com.idrsys.common.batch.flow

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.flow.*
import org.springframework.transaction.reactive.TransactionalOperator
import org.springframework.transaction.reactive.executeAndAwait
import java.time.Duration
import java.time.LocalDateTime

private val log = KotlinLogging.logger {}

/**
 * Kotlin Flow 기반 배치 처리 유틸리티
 *
 * Spring Batch의 ItemReader -> ItemProcessor -> ItemWriter 패턴을 Flow로 구현
 * 청크 기반 처리, 재시도, 건너뛰기, 트랜잭션 관리를 제공
 *
 * @param T 입력 데이터 타입
 * @param R 출력 데이터 타입
 * @param chunkSize 청크 크기 (한 번에 처리할 항목 수)
 * @param skipOnError 오류 발생 시 건너뛸지 여부 (true: 건너뛰기, false: 예외 발생)
 * @param transactionalOperator 선택적 트랜잭션 관리자 (청크당 트랜잭션)
 * @param retryPredicate 재시도 조건 람다 (기본값: 재시도 안함)
 *
 * ⚠️ **재시도 활성화 시 주의사항**:
 * - writer가 멱등성(idempotent)을 보장해야 합니다
 * - 트랜잭션 사용 시에만 안전합니다 (transactionalOperator 설정)
 * - 외부 side effect (API 호출, 파일 쓰기)가 없어야 합니다
 * - 청크 중간 실패 시 부분 처리된 데이터가 재시도될 수 있습니다
 *
 * @example
 * ```kotlin
 * // 기본 사용 (재시도 없음 - 안전)
 * val processor = FlowBatchProcessor<Source, Target>(
 *     chunkSize = 1000,
 *     skipOnError = true
 * )
 *
 * // 트랜잭션 + 재시도 (안전)
 * val processor = FlowBatchProcessor<Source, Target>(
 *     chunkSize = 1000,
 *     transactionalOperator = TransactionalOperator.create(transactionManager),
 *     retryPredicate = { _, attempt -> attempt < 3 }
 * )
 *
 * val result = processor.processBatch(
 *     reader = repository.findAll(),  // Flow<Source>
 *     processor = { source -> transform(source) },
 *     writer = { chunk -> repository.saveAll(chunk).collect() }
 * )
 * ```
 */
class FlowBatchProcessor<T, R>(
    private val chunkSize: Int = 1000,
    private val skipOnError: Boolean = true,
    private val transactionalOperator: TransactionalOperator? = null,
    private val retryPredicate: (cause: Throwable, attempt: Long) -> Boolean = { _, _ -> false }
) {

    /**
     * 배치 처리 결과 통계
     *
     * @property processedCount 성공적으로 처리된 항목 수
     * @property errorCount 오류가 발생한 항목 수
     * @property skippedCount 건너뛴 항목 수 (skipOnError=true인 경우)
     * @property duration 처리 소요 시간
     * @property startTime 처리 시작 시각
     * @property endTime 처리 종료 시각
     */
    data class BatchResult(
        val processedCount: Long,
        val errorCount: Long,
        val skippedCount: Long,
        val duration: Duration,
        val startTime: LocalDateTime,
        val endTime: LocalDateTime
    ) {
        /**
         * 전체 처리 시도 항목 수 (성공 + 건너뛴 항목)
         */
        val totalCount: Long get() = processedCount + skippedCount

        /**
         * 성공률 (0.0 ~ 1.0)
         */
        val successRate: Double get() = if (totalCount > 0) processedCount.toDouble() / totalCount else 0.0
    }

    /**
     * Flow를 청크 단위로 분할하는 확장 함수
     *
     * @param size 청크 크기
     * @return 청크로 분할된 Flow
     */
    fun <T> Flow<T>.chunked(size: Int): Flow<List<T>> = flow {
        val buffer = ArrayList<T>(size)
        collect { item ->
            buffer.add(item)
            if (buffer.size == size) {
                emit(ArrayList(buffer))
                buffer.clear()
            }
        }
        if (buffer.isNotEmpty()) emit(buffer)
    }

    /**
     * 배치 처리 실행
     *
     * Flow 기반 데이터 소스를 청크 단위로 읽어 처리하고 저장합니다.
     * 오류 처리, 재시도, 트랜잭션 관리를 자동으로 수행합니다.
     *
     * @param reader 데이터 소스 (Flow 반환)
     * @param processor 항목별 변환 로직
     * @param writer 청크 단위 저장 로직
     * @return 처리 결과 통계
     */
    suspend fun processBatch(
        reader: Flow<T>,
        processor: suspend (T) -> R?,
        writer: suspend (List<R>) -> Unit
    ): BatchResult {
        val startTime = LocalDateTime.now()
        val startMillis = System.currentTimeMillis()

        var processedCount = 0L
        var errorCount = 0L
        var skippedCount = 0L

        reader
            .map { item ->
                try {
                    val result = processor(item)
                    if (result != null) {
                        // 정상 처리
                        processedCount++
                        ProcessResult.Success(result)
                    } else {
                        // null 반환 = skip (오류 아님)
                        skippedCount++
                        ProcessResult.Skipped
                    }
                } catch (e: Exception) {
                    // 예외 = 오류
                    errorCount++
                    if (skipOnError) {
                        log.warn(e) { "항목 처리 실패 (건너뜀): $item" }
                        skippedCount++
                        ProcessResult.Skipped
                    } else {
                        throw e
                    }
                }
            }
            .filterIsInstance<ProcessResult.Success<R>>()
            .map { it.value }
            .chunked(chunkSize)
            .retryWhen { cause, attempt ->
                retryPredicate(cause, attempt).also { shouldRetry ->
                    if (shouldRetry) {
                        log.warn(cause) { "청크 처리 재시도 중... (attempt: $attempt)" }
                    }
                }
            }
            .collect { chunk ->
                // 청크당 트랜잭션 (transactionalOperator가 있는 경우)
                if (transactionalOperator != null) {
                    transactionalOperator.executeAndAwait {
                        writer(chunk)
                    }
                } else {
                    writer(chunk)
                }
            }

        val endTime = LocalDateTime.now()
        val duration = Duration.ofMillis(System.currentTimeMillis() - startMillis)

        return BatchResult(
            processedCount = processedCount,
            errorCount = errorCount,
            skippedCount = skippedCount,
            duration = duration,
            startTime = startTime,
            endTime = endTime
        )
    }

    /**
     * 처리 결과 타입 (내부 사용)
     */
    private sealed class ProcessResult<out R> {
        /**
         * 처리 성공
         */
        data class Success<R>(val value: R) : ProcessResult<R>()

        /**
         * 처리 건너뜀 (오류 발생)
         */
        object Skipped : ProcessResult<Nothing>()
    }
}
