package com.idrsys.common.batch.model

/**
 * 배치 작업 상태 코드
 *
 * 배치 작업의 실행 상태를 나타내는 enum입니다.
 * 각 상태는 문자열 코드와 매핑되어 외부 시스템과의 연동에 사용됩니다.
 *
 * @property code 상태 코드 문자열
 */
enum class BatchStatusCode(val code: String) {
    /**
     * 실행 중
     */
    RUN("BS_RUN"),

    /**
     * 완료
     */
    COMP("BS_COMP"),

    /**
     * 실패
     */
    FAIL("BS_FAIL");

    companion object {
        /**
         * 문자열 코드로부터 BatchStatusCode를 찾습니다
         *
         * @param code 상태 코드 문자열
         * @return 매칭되는 BatchStatusCode
         * @throws IllegalArgumentException 알 수 없는 코드인 경우
         */
        fun fromCode(code: String): BatchStatusCode {
            return entries.find { it.code == code }
                ?: throw IllegalArgumentException("Unknown batch status code: $code")
        }
    }
}
