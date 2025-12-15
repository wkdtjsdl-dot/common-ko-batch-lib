package com.idrsys.common.batch.model

/**
 * 배치 작업 실행 통계
 *
 * 배치 작업 실행 결과를 표준 포맷으로 제공합니다.
 * BatchJob의 execute() 메서드 반환 타입으로 사용됩니다.
 *
 * @property isSucc 성공 여부
 * @property exitCode 종료 코드 (선택적)
 * @property exitMessage 종료 메시지 (선택적)
 * @property readCount 읽은 항목 수
 * @property writeCount 쓴 항목 수 (성공 처리된 항목)
 * @property skipCount 건너뛴 항목 수
 * @property failedCount 실패한 항목 수
 */
data class JobExecStatistics(
    val isSucc: Boolean = true,
    val exitCode: String? = null,
    val exitMessage: String? = null,
    val readCount: Long = 0,
    val writeCount: Long = 0,
    val skipCount: Long = 0,
    val failedCount: Long = 0
)
