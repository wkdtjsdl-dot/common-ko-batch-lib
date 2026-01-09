# ko-batch-lib

Kotlin Coroutines-based batch processing framework with Flow DSL, chunk processing, and execution tracking.

## Package Structure

```
com.idrsys.common.batch
├── core/       # BatchJob interface, context, annotations
├── config/     # Auto-configuration
├── executor/   # Job executor, result recorder, lock manager
├── flow/       # Flow-based DSL and processor
├── model/      # Statistics, status codes, DTOs
└── recorder/   # NoOp recorder implementation
```

## Configuration

```yaml
comm-on:
  batch:
    enabled: true  # Required to activate
```

## Key Features

### 1. BatchJob Interface

```kotlin
@BatchJobComponent(jobId = "MY_JOB_ID")
class MyBatchJob : BatchJob {

    override suspend fun execute(context: BatchJobContext): JobExecStatistics {
        // Batch logic here
        return JobExecStatistics(
            isSucc = true,
            readCount = 100,
            writeCount = 95,
            skipCount = 5
        )
    }
}
```

### 2. Flow Batch DSL

Declarative batch job definition with `reader → processor → writer` pipeline.

```kotlin
@BatchJobComponent(jobId = "SYNC_USERS")
class SyncUsersBatchJob(
    private val sourceRepo: SourceRepository,
    private val targetRepo: TargetRepository
) : BatchJob {

    private val executor = flowBatchJob<SourceUser, TargetUser> {
        config {
            chunkSize = 500
            skipOnError = true
            // transactionalOperator = txOperator  // Optional
            // retryPredicate = { e, attempt -> attempt < 3 }
        }

        pipeline {
            reader { context ->
                sourceRepo.findAll()  // Returns Flow<SourceUser>
            }

            processor { item, context ->  // Optional - omit for identity
                TargetUser(id = item.id, name = item.name.uppercase())
            }

            writer { chunk, context ->
                targetRepo.saveAll(chunk).collect()
            }
        }
    }

    override suspend fun execute(context: BatchJobContext) = executor.execute(context)
}
```

### 3. BatchJobContext

```kotlin
data class BatchJobContext(
    val params: Map<String, Any>,
    val metadata: BatchJobMetadata
)

data class BatchJobMetadata(
    val isManualTrigger: Boolean,    // Manual vs scheduled
    val triggeredBy: String?,        // User ID or assignee
    val originalRunId: Long?,        // For re-runs
    val executionTime: LocalDateTime
)

// Type-safe parameter access
val targetDate: LocalDate = context.getParam("targetDate")
val limit: Int = context.getParamOrDefault("limit", 1000)
```

### 4. BatchJobExecutor

Executes registered jobs and records results.

```kotlin
@Service
class BatchScheduler(
    private val executor: BatchJobExecutor,
    private val lockManager: BatchJobLockManager
) {
    suspend fun runJob(batchJobId: Long, jobId: String) {
        if (!lockManager.tryLock(batchJobId)) {
            log.warn { "Job already running: $jobId" }
            return
        }
        try {
            executor.executeJob(
                batchJobId = batchJobId,
                jobId = jobId,
                context = BatchJobContext(
                    params = mapOf("date" to LocalDate.now()),
                    metadata = BatchJobMetadata(isManualTrigger = false)
                )
            )
        } finally {
            lockManager.unlock(batchJobId)
        }
    }
}
```

### 5. BatchResultRecorder

Implement to record execution results (DB, API, message queue, etc).

```kotlin
class MyBatchResultRecorder(private val apiClient: BatchApiClient) : BatchResultRecorder {

    override suspend fun recordStart(start: BatchRunStart): BatchRunContext {
        val response = apiClient.registerStart(start)
        return BatchRunContext(batchJobRunId = response.runId, ...)
    }

    override suspend fun recordSuccess(context: BatchRunContext, completion: BatchRunCompletion, statistics: JobExecStatistics) {
        apiClient.registerCompletion(context.batchJobRunId, completion)
    }

    override suspend fun recordFailure(context: BatchRunContext?, completion: BatchRunCompletion, error: Throwable) {
        context?.let { apiClient.registerFailure(it.batchJobRunId, completion) }
    }
}
```

Default: `NoOpBatchResultRecorder` (logs only).

### 6. BatchJobLockManager

Prevents concurrent execution of the same job.

```kotlin
lockManager.tryLock(batchJobId)    // Returns false if already running
lockManager.unlock(batchJobId)
lockManager.isLocked(batchJobId)
```

## Models

**JobExecStatistics** - Execution result
```kotlin
data class JobExecStatistics(
    val isSucc: Boolean,
    val exitCode: String?,
    val exitMessage: String?,
    val readCount: Long,
    val writeCount: Long,
    val skipCount: Long,
    val failedCount: Long
)
```

**BatchStatusCode** - Execution status
```kotlin
enum class BatchStatusCode(val code: String) {
    RUN("BS_RUN"),
    COMP("BS_COMP"),
    FAIL("BS_FAIL")
}
```

## Registered Beans

| Bean | Description |
|------|-------------|
| `batchJobRegistry` | Map<String, BatchJob> - auto-discovered jobs |
| `batchJobExecutor` | Main executor |
| `batchJobLockManager` | Concurrent execution prevention |
| `noOpBatchResultRecorder` | Default recorder (if none provided) |

## Dependencies

- Spring Boot 3.5.5
- Kotlin Coroutines Reactor (provided)
- Spring Transaction (provided, for TransactionalOperator)
- kotlin-logging-jvm (provided)
