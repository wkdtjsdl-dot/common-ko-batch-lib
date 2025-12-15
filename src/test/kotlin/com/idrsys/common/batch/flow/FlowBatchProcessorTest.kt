package com.idrsys.common.batch.flow

import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * FlowBatchProcessor 단위 테스트
 *
 * 청킹, 오류 처리, 재시도, 통계 계산 등의 기능을 검증
 */
class FlowBatchProcessorTest {

    @Test
    fun `should process all items successfully`() = runTest {
        // Given
        val processor = FlowBatchProcessor<Int, String>(
            chunkSize = 10,
            skipOnError = false
        ) { _, attempt -> attempt < 3 }

        val dataSource = flow {
            for (i in 1..100) emit(i)
        }

        // When
        val result = processor.processBatch(
            reader = dataSource,
            processor = { it.toString() },
            writer = { /* no-op */ }
        )

        // Then
        assertEquals(100L, result.processedCount)
        assertEquals(0L, result.errorCount)
        assertEquals(0L, result.skippedCount)
        assertEquals(1.0, result.successRate)
    }

    @Test
    fun `should skip failed items when skipOnError is true`() = runTest {
        // Given
        val processor = FlowBatchProcessor<Int, String>(
            chunkSize = 10,
            skipOnError = true
        )
        val dataSource = flow {
            for (i in 1..100) emit(i)
        }

        // When
        val result = processor.processBatch(
            reader = dataSource,
            processor = {
                if (it % 10 == 0) throw IllegalStateException("Error")
                it.toString()
            },
            writer = { /* no-op */ }
        )

        // Then
        assertEquals(90L, result.processedCount)  // 10개 건너뜀
        assertEquals(10L, result.errorCount)
        assertEquals(10L, result.skippedCount)
        assertEquals(0.9, result.successRate, 0.01)
    }

    @Test
    fun `should throw exception when skipOnError is false`() = runTest {
        // Given
        val processor = FlowBatchProcessor<Int, String>(
            chunkSize = 10,
            skipOnError = false
        )
        val dataSource = flow {
            for (i in 1..100) emit(i)
        }

        // When & Then
        assertThrows<IllegalStateException> {
            processor.processBatch(
                reader = dataSource,
                processor = {
                    if (it == 50) throw IllegalStateException("Error")
                    it.toString()
                },
                writer = { /* no-op */ }
            )
        }
    }

    @Test
    fun `should chunk items correctly`() = runTest {
        // Given
        val processor = FlowBatchProcessor<Int, String>(chunkSize = 25)
        val dataSource = flow {
            for (i in 1..100) emit(i)
        }
        var chunkCount = 0

        // When
        processor.processBatch(
            reader = dataSource,
            processor = { it.toString() },
            writer = { chunk ->
                chunkCount++
                assertTrue(chunk.size <= 25)
            }
        )

        // Then
        assertEquals(4, chunkCount)  // 100개 / 25 = 4 청크
    }

    @Test
    fun `should calculate success rate correctly`() = runTest {
        // Given
        val processor = FlowBatchProcessor<Int, String>(
            chunkSize = 50,
            skipOnError = true
        )
        val dataSource = flow {
            for (i in 1..200) emit(i)
        }

        // When - 25% 오류율
        val result = processor.processBatch(
            reader = dataSource,
            processor = {
                if (it % 4 == 0) throw IllegalStateException("Error")
                it.toString()
            },
            writer = { /* no-op */ }
        )

        // Then
        assertEquals(150L, result.processedCount)  // 75% 성공
        assertEquals(50L, result.errorCount)       // 25% 실패
        assertEquals(50L, result.skippedCount)
        assertEquals(200L, result.totalCount)
        assertEquals(0.75, result.successRate, 0.01)
    }

    @Test
    fun `should track processing duration`() = runTest {
        // Given
        val processor = FlowBatchProcessor<Int, String>(chunkSize = 50)
        val dataSource = flow {
            for (i in 1..100) emit(i)
        }

        // When
        val result = processor.processBatch(
            reader = dataSource,
            processor = { it.toString() },
            writer = { /* no-op */ }
        )

        // Then
        assertTrue(result.duration.toMillis() >= 0)
        assertTrue(result.endTime >= result.startTime)
    }

    @Test
    fun `should handle empty data source`() = runTest {
        // Given
        val processor = FlowBatchProcessor<Int, String>(chunkSize = 10)
        val dataSource = flow<Int> {
            // 빈 Flow
        }

        // When
        val result = processor.processBatch(
            reader = dataSource,
            processor = { it.toString() },
            writer = { /* no-op */ }
        )

        // Then
        assertEquals(0L, result.processedCount)
        assertEquals(0L, result.errorCount)
        assertEquals(0L, result.skippedCount)
        assertEquals(0.0, result.successRate)
    }

    @Test
    fun `should handle last chunk with remaining items`() = runTest {
        // Given
        val processor = FlowBatchProcessor<Int, String>(chunkSize = 30)
        val dataSource = flow {
            for (i in 1..100) emit(i)  // 30 + 30 + 30 + 10
        }
        val chunkSizes = mutableListOf<Int>()

        // When
        processor.processBatch(
            reader = dataSource,
            processor = { it.toString() },
            writer = { chunk ->
                chunkSizes.add(chunk.size)
            }
        )

        // Then
        assertEquals(4, chunkSizes.size)
        assertEquals(30, chunkSizes[0])
        assertEquals(30, chunkSizes[1])
        assertEquals(30, chunkSizes[2])
        assertEquals(10, chunkSizes[3])  // 마지막 청크는 10개
    }
}