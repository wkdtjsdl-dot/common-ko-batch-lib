package com.idrsys.common.batch.core

import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * BatchJobContextExtensions 단위 테스트
 *
 * JSON 역직렬화 시 String으로 저장된 날짜/시간 값을 LocalDateTime/LocalDate로 변환하는
 * 확장 함수들의 동작을 검증합니다.
 */
class BatchJobContextExtensionsTest {

    // ========================================
    // getLocalDateTime() Tests
    // ========================================

    @Test
    fun `getLocalDateTime should parse String to LocalDateTime`() {
        // Given
        val map = mapOf("startHH" to "2025-12-09T19:00:00")

        // When
        val result = map.getLocalDateTime("startHH")

        // Then
        assertEquals(LocalDateTime.of(2025, 12, 9, 19, 0, 0), result)
    }

    @Test
    fun `getLocalDateTime should return LocalDateTime as-is if already LocalDateTime`() {
        // Given
        val expected = LocalDateTime.of(2025, 12, 9, 19, 0, 0)
        val map = mapOf("startHH" to expected)

        // When
        val result = map.getLocalDateTime("startHH")

        // Then
        assertEquals(expected, result)
    }

    @Test
    fun `getLocalDateTime should throw when key is missing`() {
        // Given
        val map = emptyMap<String, Any>()

        // When & Then
        val exception = assertFailsWith<IllegalArgumentException> {
            map.getLocalDateTime("startHH")
        }
        assertEquals("Required parameter 'startHH' is missing", exception.message)
    }

    @Test
    fun `getLocalDateTime should throw when value has invalid type`() {
        // Given
        val map = mapOf("startHH" to 123)

        // When & Then
        val exception = assertFailsWith<IllegalArgumentException> {
            map.getLocalDateTime("startHH")
        }
        assert(exception.message!!.contains("Invalid type"))
        assert(exception.message!!.contains("startHH"))
    }

    @Test
    fun `getLocalDateTime should throw when String format is invalid`() {
        // Given
        val map = mapOf("startHH" to "invalid-datetime")

        // When & Then
        val exception = assertFailsWith<IllegalArgumentException> {
            map.getLocalDateTime("startHH")
        }
        assert(exception.message!!.contains("Invalid datetime format"))
    }

    @Test
    fun `getLocalDateTime should parse ISO-8601 datetime with milliseconds`() {
        // Given
        val map = mapOf("startHH" to "2025-12-09T19:00:00.123")

        // When
        val result = map.getLocalDateTime("startHH")

        // Then
        assertEquals(LocalDateTime.of(2025, 12, 9, 19, 0, 0, 123_000_000), result)
    }

    // ========================================
    // getLocalDateTimeOrNull() Tests
    // ========================================

    @Test
    fun `getLocalDateTimeOrNull should return null when key is missing`() {
        // Given
        val map = emptyMap<String, Any>()

        // When
        val result = map.getLocalDateTimeOrNull("startHH")

        // Then
        assertNull(result)
    }

    @Test
    fun `getLocalDateTimeOrNull should return null when value has invalid type`() {
        // Given
        val map = mapOf("startHH" to 123)

        // When
        val result = map.getLocalDateTimeOrNull("startHH")

        // Then
        assertNull(result)
    }

    @Test
    fun `getLocalDateTimeOrNull should return null when String format is invalid`() {
        // Given
        val map = mapOf("startHH" to "invalid-datetime")

        // When
        val result = map.getLocalDateTimeOrNull("startHH")

        // Then
        assertNull(result)
    }

    @Test
    fun `getLocalDateTimeOrNull should parse valid String to LocalDateTime`() {
        // Given
        val map = mapOf("startHH" to "2025-12-09T19:00:00")

        // When
        val result = map.getLocalDateTimeOrNull("startHH")

        // Then
        assertEquals(LocalDateTime.of(2025, 12, 9, 19, 0, 0), result)
    }

    // ========================================
    // getLocalDate() Tests
    // ========================================

    @Test
    fun `getLocalDate should parse String to LocalDate`() {
        // Given
        val map = mapOf("targetDate" to "2025-12-09")

        // When
        val result = map.getLocalDate("targetDate")

        // Then
        assertEquals(LocalDate.of(2025, 12, 9), result)
    }

    @Test
    fun `getLocalDate should return LocalDate as-is if already LocalDate`() {
        // Given
        val expected = LocalDate.of(2025, 12, 9)
        val map = mapOf("targetDate" to expected)

        // When
        val result = map.getLocalDate("targetDate")

        // Then
        assertEquals(expected, result)
    }

    @Test
    fun `getLocalDate should throw when key is missing`() {
        // Given
        val map = emptyMap<String, Any>()

        // When & Then
        val exception = assertFailsWith<IllegalArgumentException> {
            map.getLocalDate("targetDate")
        }
        assertEquals("Required parameter 'targetDate' is missing", exception.message)
    }

    @Test
    fun `getLocalDate should throw when value has invalid type`() {
        // Given
        val map = mapOf("targetDate" to 123)

        // When & Then
        val exception = assertFailsWith<IllegalArgumentException> {
            map.getLocalDate("targetDate")
        }
        assert(exception.message!!.contains("Invalid type"))
    }

    // ========================================
    // getLocalDateOrNull() Tests
    // ========================================

    @Test
    fun `getLocalDateOrNull should return null when key is missing`() {
        // Given
        val map = emptyMap<String, Any>()

        // When
        val result = map.getLocalDateOrNull("targetDate")

        // Then
        assertNull(result)
    }

    @Test
    fun `getLocalDateOrNull should parse valid String to LocalDate`() {
        // Given
        val map = mapOf("targetDate" to "2025-12-09")

        // When
        val result = map.getLocalDateOrNull("targetDate")

        // Then
        assertEquals(LocalDate.of(2025, 12, 9), result)
    }

    // ========================================
    // Integration Test: JSON Deserialization Scenario
    // ========================================

    @Test
    fun `should handle JSON-deserialized params with String datetime values`() {
        // Given - Simulating JSON deserialization result
        // When ObjectMapper deserializes {"startHH":"2025-12-09T19:00:00","endHH":"2025-12-09T20:00:00"}
        // to Map<String, Any>, datetime strings remain as String
        val jsonDeserializedParams = mapOf(
            "startHH" to "2025-12-09T19:00:00",  // String (from JSON)
            "endHH" to "2025-12-09T20:00:00"
        )

        // When
        val startHH = jsonDeserializedParams.getLocalDateTime("startHH")
        val endHH = jsonDeserializedParams.getLocalDateTime("endHH")

        // Then
        assertEquals(LocalDateTime.of(2025, 12, 9, 19, 0, 0), startHH)
        assertEquals(LocalDateTime.of(2025, 12, 9, 20, 0, 0), endHH)
    }
}