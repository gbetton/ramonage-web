package com.gbetton.ramonage.feature.contacts

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated

/** The Google account whose contacts receive the customers of this instance, and how its access is kept. */
@ConfigurationProperties("ramonage.google-contacts")
@Validated
data class GoogleContactsProperties(
    /** Set per instance: the test instance never writes to the contacts of production. */
    @field:NotBlank @field:Email val account: String,
    /** The key that encrypts the access kept in the database: 32 random bytes, in hexadecimal. */
    @field:Pattern(regexp = "[0-9a-f]{64}") val tokenKey: String,
)
