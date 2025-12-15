package com.idrsys.common.batch.core

import org.springframework.core.annotation.AliasFor
import org.springframework.stereotype.Component
import kotlin.annotation.AnnotationRetention
import kotlin.annotation.AnnotationTarget

/**
 * 배치 작업 컴포넌트 등록 어노테이션
 *
 * BatchJob 인터페이스를 구현한 클래스에 사용하며,
 * jobId를 명시적으로 지정하여 BatchJobExecutor에서 식별할 수 있도록 합니다.
 *
 * @property jobId 배치 작업 고유 ID (DB의 batch_job_info.job_id와 일치해야 함)
 *
 * @see BatchJob
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@Component  // Spring Component로 등록
annotation class BatchJobComponent(
    /**
     * 배치 작업 ID
     * - BatchJobExecutor에서 작업을 찾을 때 사용하는 key
     * - base-service의 batch_job_info.job_id 값과 일치해야 함
     * - @Component의 value와 연결됨 (bean name으로 사용)
     */
    @get:AliasFor(annotation = Component::class, attribute = "value")
    val jobId: String
)
