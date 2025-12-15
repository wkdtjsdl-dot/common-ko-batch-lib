package com.idrsys.common.batch.model

import java.time.LocalDateTime

/**
 * 배치 실행 완료 정보
 *
 * recordSuccess() 또는 recordFailure() 호출 시 전달하는 파라미터입니다.
 * 배치 작업 완료 상태를 기록하기 위한 메타데이터를 포함합니다.
 *
 * @property batchStatus 배치 상태 (COMP 또는 FAIL)
 * @property endTime 실행 종료 시각
 * @property processedCount 처리된 항목 수 (선택적)
 * @property resultMessage 결과 메시지 (성공 메시지 또는 에러 스택트레이스)
 * @property updater 갱신자
 */
data class BatchRunCompletion(
    val batchStatus: BatchStatusCode,
    val endTime: LocalDateTime,
    val processedCount: Int?,
    val resultMessage: String?,
    val updater: String
)
