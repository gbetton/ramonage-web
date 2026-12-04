package com.gbetton.ramonage.feature.instance

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated

/**
 * The instance this deployment serves. Each instance is a separate deployment with its own database and
 * configuration, selected by the Spring profile of the same name (`test` or `production`).
 */
@ConfigurationProperties("ramonage.instance")
@Validated
data class InstanceProperties(
    val id: InstanceId,
    /** The administrator who can always sign in to this instance and cannot be removed. */
    @field:NotBlank @field:Email val defaultAdminEmail: String,
)

enum class InstanceId(
    /** Value stored in the database and exposed by the API. */
    val value: String,
) {
    TEST("test"),
    PRODUCTION("production"),
}
