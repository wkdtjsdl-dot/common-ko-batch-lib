package com.idrsys.common.batch.flow

import com.idrsys.common.batch.core.BatchJobContext
import com.idrsys.common.batch.core.BatchJobMetadata
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * FlowBatchDsl 단위 테스트
 *
 * Hierarchical DSL 패턴의 구문, 동작, 스코프 안전성을 검증합니다.
 */
class FlowBatchDslTest {

    @Test
    fun `should build executor with hierarchical config and pipeline blocks`() = runTest {
        // Given & When
        val executor = flowBatchJob<Int, String> {
            config {
                chunkSize = 10
                skipOnError = true
            }

            pipeline {
                reader { createTestFlow(10) }
                processor { item, _ -> "item-$item" }
                writer { _, _ -> }
            }
        }

        // Then
        assertNotNull(executor, "Executor should not be null")
    }

    @Test
    fun `should throw when reader is missing in pipeline`() {
        // Given & When & Then
        val exception = assertFailsWith<IllegalArgumentException> {
            flowBatchJob<Int, String> {
                config {
                    chunkSize = 10
                }

                pipeline {
                    processor { item, _ -> "item-$item" }
                    writer { _, _ -> }
                }
            }
        }
        assertTrue(exception.message!!.contains("reader"), "Exception should mention reader")
    }

    @Test
    fun `should throw when writer is missing in pipeline`() {
        // Given & When & Then
        val exception = assertFailsWith<IllegalArgumentException> {
            flowBatchJob<Int, String> {
                config {
                    chunkSize = 10
                }

                pipeline {
                    reader { createTestFlow(10) }
                    processor { item, _ -> "item-$item" }
                }
            }
        }
        assertTrue(exception.message!!.contains("writer"), "Exception should mention writer")
    }

    @Test
    fun `should allow processor to be optional in pipeline`() {
        // Given & When
        val executor = flowBatchJob<Int, Int> {
            config {
                chunkSize = 10
            }

            pipeline {
                reader { createTestFlow(10) }
                // processor 생략
                writer { _, _ -> }
            }
        }

        // Then
        assertNotNull(executor, "Executor should build without processor")
    }

    @Test
    fun `should apply default config values when config block is omitted`() = runTest {
        // Given & When
        val executor = flowBatchJob<Int, String> {
            // config 블록 생략 - 기본값 사용
            pipeline {
                reader { createTestFlow(10) }
                processor { item, _ -> "item-$item" }
                writer { _, _ -> }
            }
        }

        // Then
        assertNotNull(executor, "Executor should use default config values")
    }

    @Test
    fun `should execute with processor configured in pipeline`() = runTest {
        // Given
        val context = BatchJobContext(
            params = mapOf("count" to 50)
        )

        val executor = flowBatchJob<Int, String> {
            config {
                chunkSize = 10
            }

            pipeline {
                reader { ctx -> createTestFlow(ctx.params["count"] as Int) }
                processor { item, _ -> "processed-$item" }
                writer { _, _ -> }
            }
        }

        // When
        val result = executor.execute(context)

        // Then
        assertTrue(result.isSucc, "Batch should succeed")
        assertEquals(50L, result.readCount, "Should read 50 items")
        assertEquals(50L, result.writeCount, "Should write 50 items")
    }

    @Test
    fun `should execute without processor as identity`() = runTest {
        // Given
        val context = BatchJobContext(
            params = mapOf("count" to 30)
        )

        val executor = flowBatchJob<Int, Int> {
            config {
                chunkSize = 10
            }

            pipeline {
                reader { ctx -> createTestFlow(ctx.params["count"] as Int) }
                // processor 없음 - identity
                writer { _, _ -> }
            }
        }

        // When
        val result = executor.execute(context)

        // Then
        assertTrue(result.isSucc, "Batch should succeed")
        assertEquals(30L, result.readCount, "Should read 30 items")
        assertEquals(30L, result.writeCount, "Should write 30 items (identity)")
    }

    @Test
    fun `should pass context to reader in pipeline`() = runTest {
        // Given
        var receivedContext: BatchJobContext? = null
        val expectedParams = mapOf("key" to "value")
        val context = BatchJobContext(params = expectedParams)

        val executor = flowBatchJob<Int, Int> {
            pipeline {
                reader { ctx ->
                    receivedContext = ctx
                    createTestFlow(5)
                }
                writer { _, _ -> }
            }
        }

        // When
        executor.execute(context)

        // Then
        assertNotNull(receivedContext, "Context should be passed to reader")
        assertEquals(expectedParams, receivedContext!!.params, "Context params should match")
    }

    @Test
    fun `should pass item and context to processor in pipeline`() = runTest {
        // Given
        val receivedItems = mutableListOf<Int>()
        var receivedContext: BatchJobContext? = null
        val expectedParams = mapOf("key" to "value")
        val context = BatchJobContext(params = expectedParams)

        val executor = flowBatchJob<Int, String> {
            pipeline {
                reader { createTestFlow(5) }
                processor { item, ctx ->
                    receivedItems.add(item)
                    receivedContext = ctx
                    "item-$item"
                }
                writer { _, _ -> }
            }
        }

        // When
        executor.execute(context)

        // Then
        assertEquals(5, receivedItems.size, "Should process 5 items")
        assertEquals(listOf(1, 2, 3, 4, 5), receivedItems, "Should process all items")
        assertNotNull(receivedContext, "Context should be passed to processor")
        assertEquals(expectedParams, receivedContext!!.params, "Context params should match")
    }

    @Test
    fun `should pass chunk and context to writer in pipeline`() = runTest {
        // Given
        val receivedChunks = mutableListOf<List<String>>()
        var receivedContext: BatchJobContext? = null
        val expectedParams = mapOf("key" to "value")
        val context = BatchJobContext(params = expectedParams)

        val executor = flowBatchJob<Int, String> {
            config {
                chunkSize = 3
            }

            pipeline {
                reader { createTestFlow(10) }
                processor { item, _ -> "item-$item" }
                writer { chunk, ctx ->
                    receivedChunks.add(chunk)
                    receivedContext = ctx
                }
            }
        }

        // When
        executor.execute(context)

        // Then
        // 10 items / 3 chunk size = 4 chunks (3, 3, 3, 1)
        assertEquals(4, receivedChunks.size, "Should write 4 chunks")
        assertEquals(3, receivedChunks[0].size, "First chunk should have 3 items")
        assertEquals(3, receivedChunks[1].size, "Second chunk should have 3 items")
        assertEquals(3, receivedChunks[2].size, "Third chunk should have 3 items")
        assertEquals(1, receivedChunks[3].size, "Last chunk should have 1 item")
        assertNotNull(receivedContext, "Context should be passed to writer")
        assertEquals(expectedParams, receivedContext!!.params, "Context params should match")
    }

    @Test
    fun `should handle manual trigger context in pipeline`() = runTest {
        // Given
        var manualTriggerChecked = false
        var triggeredBy: String? = null

        val context = BatchJobContext(
            metadata = BatchJobMetadata(
                isManualTrigger = true,
                triggeredBy = "admin@test.com"
            )
        )

        val executor = flowBatchJob<Int, String> {
            config {
                chunkSize = 5
            }

            pipeline {
                reader { ctx ->
                    if (ctx.metadata.isManualTrigger) {
                        manualTriggerChecked = true
                        triggeredBy = ctx.metadata.triggeredBy
                    }
                    createTestFlow(5)
                }
                processor { item, _ -> "item-$item" }
                writer { _, _ -> }
            }
        }

        // When
        val result = executor.execute(context)

        // Then
        assertTrue(result.isSucc, "Batch should succeed")
        assertTrue(manualTriggerChecked, "Manual trigger should be checked")
        assertEquals("admin@test.com", triggeredBy, "Triggered by should match")
    }

    @Test
    fun `should allow config and pipeline blocks to be defined separately`() = runTest {
        // Given
        var configChunkSize = 0
        var pipelineExecuted = false

        val executor = flowBatchJob<Int, String> {
            config {
                chunkSize = 25
                configChunkSize = 25
                skipOnError = false
            }

            pipeline {
                reader {
                    pipelineExecuted = true
                    createTestFlow(5)
                }
                processor { item, _ -> "item-$item" }
                writer { _, _ -> }
            }
        }

        val context = BatchJobContext()

        // When
        val result = executor.execute(context)

        // Then
        assertTrue(result.isSucc, "Batch should succeed")
        assertEquals(25, configChunkSize, "Config should be applied")
        assertTrue(pipelineExecuted, "Pipeline should execute")
    }

    @Test
    fun `should support complex nested config and pipeline blocks`() = runTest {
        // Given
        val context = BatchJobContext(
            params = mapOf("inputCount" to 100),
            metadata = BatchJobMetadata(
                isManualTrigger = true,
                triggeredBy = "user@test.com"
            )
        )

        val executor = flowBatchJob<Int, String> {
            config {
                chunkSize = 20
                skipOnError = true
                retryPredicate = { cause, attempt ->
                    attempt < 3 && cause is IllegalStateException
                }
            }

            pipeline {
                reader { ctx ->
                    val count = ctx.params["inputCount"] as Int
                    createTestFlow(count)
                }

                processor { item, ctx ->
                    if (ctx.metadata.isManualTrigger) {
                        "manual-$item"
                    } else {
                        "auto-$item"
                    }
                }

                writer { chunk, ctx ->
                    // Writer logic
                }
            }
        }

        // When
        val result = executor.execute(context)

        // Then
        assertTrue(result.isSucc, "Batch should succeed")
        assertEquals(100L, result.readCount, "Should read 100 items")
        assertEquals(100L, result.writeCount, "Should write 100 items")
    }

    /**
     * 테스트용 Flow 생성
     */
    private fun createTestFlow(count: Int): Flow<Int> = flow {
        for (i in 1..count) {
            emit(i)
        }
    }
}