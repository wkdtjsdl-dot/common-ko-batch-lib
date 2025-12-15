package com.idrsys.common.batch.core

import java.time.LocalDate
import java.time.LocalDateTime

/**
 * BatchJobContext 및 Map<String, Any> 확장 함수
 *
 * JSON 역직렬화 시 String으로 저장된 날짜/시간 값을 안전하게 변환합니다.
 */

/**
 * Map에서 LocalDateTime 파라미터를 안전하게 가져옵니다
 *
 * JSON 역직렬화 시 String으로 저장된 ISO-8601 형식의 datetime을 LocalDateTime으로 변환합니다.
 *
 * @param key 파라미터 키
 * @return LocalDateTime 값
 * @throws IllegalArgumentException key가 없거나 변환 불가능한 타입인 경우
 */
fun Map<String, Any>.getLocalDateTime(key: String): LocalDateTime {
    val value = this[key] ?: throw IllegalArgumentException("Required parameter '$key' is missing")

    return when (value) {
        is LocalDateTime -> value
        is String -> try {
            LocalDateTime.parse(value)
        } catch (e: Exception) {
            throw IllegalArgumentException("Invalid datetime format for '$key': $value", e)
        }
        else -> throw IllegalArgumentException("Invalid type for '$key': expected String or LocalDateTime, got ${value::class.simpleName}")
    }
}

/**
 * Map에서 LocalDateTime 파라미터를 안전하게 가져옵니다 (nullable)
 *
 * @param key 파라미터 키
 * @return LocalDateTime 값 또는 null
 */
fun Map<String, Any>.getLocalDateTimeOrNull(key: String): LocalDateTime? {
    val value = this[key] ?: return null

    return when (value) {
        is LocalDateTime -> value
        is String -> try {
            LocalDateTime.parse(value)
        } catch (e: Exception) {
            null
        }
        else -> null
    }
}

/**
 * Map에서 LocalDate 파라미터를 안전하게 가져옵니다
 *
 * @param key 파라미터 키
 * @return LocalDate 값
 * @throws IllegalArgumentException key가 없거나 변환 불가능한 타입인 경우
 */
fun Map<String, Any>.getLocalDate(key: String): LocalDate {
    val value = this[key] ?: throw IllegalArgumentException("Required parameter '$key' is missing")

    return when (value) {
        is LocalDate -> value
        is String -> try {
            LocalDate.parse(value)
        } catch (e: Exception) {
            throw IllegalArgumentException("Invalid date format for '$key': $value", e)
        }
        else -> throw IllegalArgumentException("Invalid type for '$key': expected String or LocalDate, got ${value::class.simpleName}")
    }
}

/**
 * Map에서 LocalDate 파라미터를 안전하게 가져옵니다 (nullable)
 *
 * @param key 파라미터 키
 * @return LocalDate 값 또는 null
 */
fun Map<String, Any>.getLocalDateOrNull(key: String): LocalDate? {
    val value = this[key] ?: return null

    return when (value) {
        is LocalDate -> value
        is String -> try {
            LocalDate.parse(value)
        } catch (e: Exception) {
            null
        }
        else -> null
    }
}
