package com.idrsys.common.batch.flow

import com.idrsys.common.batch.core.BatchJobContext
import kotlinx.coroutines.flow.Flow
import org.springframework.transaction.reactive.TransactionalOperator

/**
 * Kotlin DSL Marker for FlowBatchJob DSL
 *
 * @DslMarker를 사용하여 DSL 블록 내에서의 스코프를 명확하게 정의합니다.
 * 부모 스코프로의 암시적 접근을 방지하여 컴파일 시점에 범위 위반을 감지합니다.
 */
@DslMarker
annotation class FlowBatchDslMarker

/**
 * Flow 기반 배치 작업을 구성하는 Hierarchical DSL Builder
 *
 * Kotlin DSL 패턴을 사용하여 배치 작업을 선언적으로 구성합니다.
 * config와 pipeline 블록을 분리하여 설정과 로직을 명확히 구분합니다.
 *
 * ## 주요 특징
 * - **Hierarchical 구조**: config / pipeline 블록으로 관심사 분리
 * - **Context 전체 접근**: reader, processor, writer에서 context.metadata, context.params 사용 가능
 * - **Processor 선택적**: 변환 없는 배치는 processor 생략 시 identity 자동 적용
 * - **Type-safe DSL**: @DslMarker로 스코프 안전성 보장
 *
 * ## 사용 예시
 * ```kotlin
 * @BatchJobComponent(jobId = "MY_BATCH_JOB")
 * class MyBatchJob : BatchJob {
 *
 *     private val executor = flowBatchJob<SourceData, TargetData> {
 *         config {
 *             chunkSize = 500
 *             skipOnError = true
 *         }
 *
 *         pipeline {
 *             reader { context ->
 *                 if (context.metadata.isManualTrigger) {
 *                     log.info { "수동 실행 by ${context.metadata.triggeredBy}" }
 *                 }
 *                 sourceRepository.findAll()
 *             }
 *
 *             processor { item, context ->
 *                 TargetData(id = item.id, value = item.value.uppercase())
 *             }
 *
 *             writer { chunk, context ->
 *                 targetRepository.saveAll(chunk).collect()
 *             }
 *         }
 *     }
 *
 *     override suspend fun execute(context: BatchJobContext): JobExecStatistics {
 *         return executor.execute(context)
 *     }
 * }
 * ```
 *
 * @param T 입력 데이터 타입 (reader가 생성하는 Flow의 원소 타입)
 * @param R 출력 데이터 타입 (processor가 변환한 결과 타입, writer가 저장하는 타입)
 *
 * @see FlowBatchJobExecutor
 * @see BatchJobContext
 * @see FlowBatchProcessor
 */
@FlowBatchDslMarker
class FlowBatchDslBuilder<T, R> {
    private val configBuilder = ConfigBuilder()
    private val pipelineBuilder = PipelineBuilder<T, R>()

    /**
     * 배치 작업 설정 블록
     *
     * 청크 크기, 오류 처리 방식, 트랜잭션, 재시도 등의 설정을 정의합니다.
     *
     * @param block 설정 블록 람다
     */
    fun config(block: ConfigBuilder.() -> Unit) {
        configBuilder.block()
    }

    /**
     * 배치 작업 파이프라인 블록
     *
     * reader, processor, writer를 정의하여 데이터 처리 파이프라인을 구성합니다.
     *
     * @param block 파이프라인 블록 람다
     */
    fun pipeline(block: PipelineBuilder<T, R>.() -> Unit) {
        pipelineBuilder.block()
    }

    /**
     * FlowBatchJobExecutor를 생성합니다
     *
     * config와 pipeline 블록에서 정의한 설정을 기반으로 실행자를 생성합니다.
     * pipeline의 reader와 writer는 필수이며, 설정되지 않으면 예외가 발생합니다.
     *
     * @return FlowBatchJobExecutor 인스턴스
     * @throws IllegalArgumentException reader 또는 writer가 설정되지 않은 경우
     */
    internal fun build(): FlowBatchJobExecutor<T, R> {
        pipelineBuilder.validate()

        return FlowBatchJobExecutor(
            chunkSize = configBuilder.chunkSize,
            skipOnError = configBuilder.skipOnError,
            transactionalOperator = configBuilder.transactionalOperator,
            retryPredicate = configBuilder.retryPredicate,
            reader = pipelineBuilder.reader!!,
            processor = pipelineBuilder.processor,
            writer = pipelineBuilder.writer!!
        )
    }
}

/**
 * 배치 작업 설정 빌더
 *
 * config 블록 내에서 배치 작업의 설정을 정의합니다.
 */
@FlowBatchDslMarker
class ConfigBuilder {
    /**
     * 청크 크기
     *
     * 한 번에 처리할 데이터의 개수를 지정합니다.
     * 너무 크면 메모리 부족, 너무 작으면 I/O 오버헤드가 증가할 수 있습니다.
     *
     * 기본값: 1000
     */
    var chunkSize: Int = 1000

    /**
     * 오류 발생 시 건너뛰기 여부
     *
     * - true: processor에서 예외 발생 시 해당 항목만 건너뛰고 계속 진행
     * - false: processor에서 예외 발생 시 전체 배치 실패
     *
     * 기본값: true
     */
    var skipOnError: Boolean = true

    /**
     * 트랜잭션 관리자
     *
     * 청크 단위로 트랜잭션을 적용하려면 TransactionalOperator를 제공합니다.
     * 재시도 기능을 사용할 경우 반드시 설정해야 합니다.
     *
     * 기본값: null (트랜잭션 없음)
     */
    var transactionalOperator: TransactionalOperator? = null

    /**
     * 재시도 조건
     *
     * 청크 저장 실패 시 재시도 여부를 결정하는 predicate입니다.
     * 재시도 기능을 사용할 경우 transactionalOperator도 함께 설정해야 합니다.
     *
     * 파라미터:
     * - cause: 발생한 예외
     * - attempt: 현재 시도 횟수
     *
     * 반환값:
     * - true: 재시도 수행
     * - false: 재시도 안함
     *
     * 기본값: { _, _ -> false } (재시도 안함)
     */
    var retryPredicate: (Throwable, Long) -> Boolean = { _, _ -> false }
}

/**
 * 배치 작업 파이프라인 빌더
 *
 * pipeline 블록 내에서 reader, processor, writer를 정의합니다.
 *
 * @param T 입력 데이터 타입
 * @param R 출력 데이터 타입
 */
@FlowBatchDslMarker
class PipelineBuilder<T, R> {
    internal var reader: (suspend (BatchJobContext) -> Flow<T>)? = null
    internal var processor: (suspend (T, BatchJobContext) -> R?)? = null
    internal var writer: (suspend (List<R>, BatchJobContext) -> Unit)? = null

    /**
     * 데이터 소스를 생성하는 reader를 설정합니다 (필수)
     *
     * 배치 작업에서 처리할 데이터를 Flow로 제공합니다.
     * BatchJobContext를 통해 params, metadata에 접근할 수 있습니다.
     *
     * @param block Reader 람다 (context를 받아 Flow<T> 반환)
     */
    fun reader(block: suspend (BatchJobContext) -> Flow<T>) {
        this.reader = block
    }

    /**
     * 데이터 변환 processor를 설정합니다 (선택적)
     *
     * 입력 데이터(T)를 출력 데이터(R)로 변환하는 로직을 제공합니다.
     * BatchJobContext를 통해 metadata 등에 접근할 수 있습니다.
     *
     * **생략 가능**: processor를 설정하지 않으면 identity 함수가 자동 적용됩니다.
     * (T == R인 경우에만 사용 가능)
     *
     * @param block Processor 람다 (item과 context를 받아 R 반환)
     */
    fun processor(block: suspend (T, BatchJobContext) -> R?) {
        this.processor = block
    }

    /**
     * 청크를 저장하는 writer를 설정합니다 (필수)
     *
     * 변환된 데이터를 청크 단위로 저장합니다.
     * BatchJobContext를 통해 metadata 등에 접근할 수 있습니다.
     *
     * @param block Writer 람다 (chunk와 context를 받아 저장)
     */
    fun writer(block: suspend (List<R>, BatchJobContext) -> Unit) {
        this.writer = block
    }

    /**
     * Pipeline 설정의 유효성을 검증합니다
     *
     * reader와 writer는 필수이며, 설정되지 않으면 예외가 발생합니다.
     *
     * @throws IllegalArgumentException reader 또는 writer가 설정되지 않은 경우
     */
    internal fun validate() {
        requireNotNull(reader) { "reader must be configured in pipeline block" }
        requireNotNull(writer) { "writer must be configured in pipeline block" }
    }
}

/**
 * Flow 기반 배치 작업을 생성하는 DSL 초대 함수
 *
 * Kotlin DSL 패턴을 사용하여 배치 작업을 선언적으로 구성합니다.
 * Lambda with receiver 패턴을 통해 FlowBatchDslBuilder의 메서드를 직접 호출할 수 있습니다.
 *
 * ## 사용 예시
 * ```kotlin
 * val executor = flowBatchJob<SourceData, TargetData> {
 *     config {
 *         chunkSize = 100
 *         skipOnError = true
 *     }
 *
 *     pipeline {
 *         reader { context -> repository.findAll() }
 *         processor { item, context -> transform(item) }
 *         writer { chunk, context -> repository.saveAll(chunk).collect() }
 *     }
 * }
 * ```
 *
 * @param T 입력 데이터 타입
 * @param R 출력 데이터 타입
 * @param block DSL 블록 람다 (FlowBatchDslBuilder의 확장 함수)
 * @return FlowBatchJobExecutor 인스턴스
 */
fun <T, R> flowBatchJob(
    block: FlowBatchDslBuilder<T, R>.() -> Unit
): FlowBatchJobExecutor<T, R> {
    val builder = FlowBatchDslBuilder<T, R>()
    builder.block()
    return builder.build()
}
