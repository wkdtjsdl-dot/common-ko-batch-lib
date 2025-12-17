package com.idrsys.common.batch.executor

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.sync.Mutex
import org.springframework.stereotype.Component
import java.util.concurrent.ConcurrentHashMap

/**
 * 배치 작업 실행 잠금 관리자
 *
 * 동일 배치 작업의 중복 실행을 방지하기 위한 중앙 집중식 Mutex 관리
 * - 스케줄러에 의한 자동 실행
 * - Kafka 이벤트에 의한 수동 실행
 * 위 두 경로 모두에서 동일한 Mutex를 사용하여 동시 실행 방지
 */
@Component
class BatchJobLockManager {
    private val log = KotlinLogging.logger {}

    // 각 배치 작업의 실행 중복 방지를 위한 Mutex 관리
    private val jobMutexes = ConcurrentHashMap<Long, Mutex>()

    /**
     * 배치 작업 실행 잠금 시도
     *
     * @param batchJobId 배치 작업 ID
     * @return 잠금 성공 시 true, 이미 실행 중이면 false
     */
    fun tryLock(batchJobId: Long): Boolean {
        val mutex = jobMutexes.computeIfAbsent(batchJobId) { Mutex() }
        return mutex.tryLock()
    }

    /**
     * 배치 작업 실행 잠금 해제
     *
     * @param batchJobId 배치 작업 ID
     */
    fun unlock(batchJobId: Long) {
        jobMutexes[batchJobId]?.let { mutex ->
            if (mutex.isLocked) {
                mutex.unlock()
            } else {
                log.warn { "배치 작업 Mutex가 이미 해제됨: $batchJobId" }
            }
        } ?: log.warn { "배치 작업 Mutex를 찾을 수 없습니다: $batchJobId" }
    }

    /**
     * 배치 작업의 Mutex 제거 (스케줄 취소 시)
     *
     * @param batchJobId 배치 작업 ID
     */
    fun removeLock(batchJobId: Long) {
        jobMutexes.remove(batchJobId)
        log.debug { "배치 작업 Mutex 제거: $batchJobId" }
    }

    /**
     * 모든 Mutex 제거 (전체 취소 시)
     */
    fun clearAllLocks() {
        jobMutexes.clear()
        log.info { "모든 배치 작업 Mutex 제거 완료" }
    }

    /**
     * 배치 작업 실행 중 여부 확인
     *
     * @param batchJobId 배치 작업 ID
     * @return 실행 중이면 true
     */
    fun isLocked(batchJobId: Long): Boolean {
        return jobMutexes[batchJobId]?.isLocked ?: false
    }
}
