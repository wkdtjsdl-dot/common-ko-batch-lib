package com.idrsys.common.batch.config

import com.idrsys.common.batch.core.BatchJob
import com.idrsys.common.batch.core.BatchJobComponent
import com.idrsys.common.batch.executor.BatchJobExecutor
import com.idrsys.common.batch.executor.BatchJobLockManager
import com.idrsys.common.batch.executor.BatchResultRecorder
import com.idrsys.common.batch.recorder.NoOpBatchResultRecorder
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean

/**
 * Spring Boot Auto-Configuration for Batch Framework
 *
 * 배치 프레임워크를 자동으로 구성합니다.
 *
 * ## 활성화 방법
 * application.yml에 다음 설정을 추가하여 opt-in 방식으로 활성화합니다:
 * ```yaml
 * comm-on:
 *   batch:
 *     enabled: true
 * ```
 *
 * ## 제공하는 Bean:
 * - **batchJobRegistry**: @BatchJobComponent로 등록된 모든 배치 작업 맵
 * - **noOpBatchResultRecorder**: BatchResultRecorder 기본 구현 (로깅만 수행)
 * - **batchJobExecutor**: 배치 작업 실행기
 *
 * ## 커스터마이징:
 * - BatchResultRecorder bean을 직접 정의하면 NoOpBatchResultRecorder 대신 사용됩니다
 * - BatchJobExecutor bean을 직접 정의하면 auto-configuration이 적용되지 않습니다
 */
@AutoConfiguration
@ConditionalOnProperty(
    prefix = "comm-on.batch",
    name = ["enabled"],
    havingValue = "true",
    matchIfMissing = false
)
@EnableConfigurationProperties(BatchProperties::class)
class BatchAutoConfiguration {

    /**
     * Auto-discover all @BatchJobComponent beans and create job registry
     *
     * Spring이 발견한 모든 BatchJob 구현체를 Map으로 변환합니다.
     * Map의 key는 @BatchJobComponent 어노테이션의 jobId 값입니다.
     *
     * @param batchJobs Spring이 발견한 모든 BatchJob bean 리스트
     * @return jobId → BatchJob 맵
     * @throws IllegalStateException BatchJob에 @BatchJobComponent가 없는 경우
     */
    @Bean
    fun batchJobRegistry(batchJobs: List<BatchJob>): Map<String, BatchJob> {
        return batchJobs.associateBy { job ->
            // Extract jobId from @BatchJobComponent annotation
            val annotation = job::class.annotations
                .filterIsInstance<BatchJobComponent>()
                .firstOrNull()

            annotation?.jobId
                ?: throw IllegalStateException(
                    "BatchJob must be annotated with @BatchJobComponent: ${job::class.simpleName}"
                )
        }
    }

    /**
     * Default no-op recorder if no implementation provided
     *
     * BatchResultRecorder가 구성되지 않은 경우 기본으로 제공되는 No-op 구현체입니다.
     * 실제 기록은 하지 않고 로그만 출력합니다.
     *
     * 커스텀 구현체를 사용하려면 BatchResultRecorder bean을 직접 정의하세요.
     *
     * @return NoOpBatchResultRecorder 인스턴스
     */
    @Bean
    @ConditionalOnMissingBean(BatchResultRecorder::class)
    fun noOpBatchResultRecorder(): BatchResultRecorder {
        return NoOpBatchResultRecorder()
    }

    /**
     * Main batch job executor
     *
     * 배치 작업을 실행하고 결과를 기록하는 핵심 컴포넌트입니다.
     *
     * @param jobRegistry Auto-discovered batch job registry
     * @param recorder Batch result recorder (custom or NoOp)
     * @return BatchJobExecutor 인스턴스
     */
    @Bean
    @ConditionalOnMissingBean
    fun batchJobExecutor(
        jobRegistry: Map<String, BatchJob>,
        recorder: BatchResultRecorder
    ): BatchJobExecutor {
        return BatchJobExecutor(jobRegistry, recorder)
    }

    /**
     * Main batch job executor
     *
     * 배치 작업을 실행하고 결과를 기록하는 핵심 컴포넌트입니다.
     *
     * @param jobRegistry Auto-discovered batch job registry
     * @param recorder Batch result recorder (custom or NoOp)
     * @return BatchJobExecutor 인스턴스
     */
    @Bean
    @ConditionalOnMissingBean
    fun batchJobLockManager(): BatchJobLockManager {
        return BatchJobLockManager()
    }
}
