package com.idrsys.common.batch.config

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * Batch Framework Configuration Properties
 *
 * application.yml에서 배치 프레임워크 설정을 관리합니다.
 *
 * ## 설정 예시:
 * ```yaml
 * comm-on:
 *   batch:
 *     enabled: true
 * ```
 *
 * @property enabled 배치 프레임워크 활성화 여부 (기본값: false)
 */
@ConfigurationProperties(prefix = "comm-on.batch")
data class BatchProperties(
    val enabled: Boolean = false
)
