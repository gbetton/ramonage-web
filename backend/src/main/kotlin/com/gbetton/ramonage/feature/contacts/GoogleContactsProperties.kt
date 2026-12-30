package com.gbetton.ramonage.feature.contacts

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated
import java.net.URI
import java.time.Duration

/**
 * The Google account whose contacts receive the customers of this instance, and its calendar the appointments, and how
 * its access is kept.
 */
@ConfigurationProperties("ramonage.google-contacts")
@Validated
data class GoogleContactsProperties(
    /** Set per instance: the test instance never writes to the contacts of production. */
    @field:NotBlank @field:Email val account: String,
    /** The key that encrypts the access kept in the database: 32 random bytes, in hexadecimal. */
    @field:Pattern(regexp = "[0-9a-f]{64}") val tokenKey: String,
    /** The Google People API, which manages the contacts. */
    val peopleUrl: URI = URI.create("https://people.googleapis.com"),
    /** The Google Calendar API, which manages the calendar of the appointments. */
    val calendarUrl: URI = URI.create("https://www.googleapis.com"),
    /** How long to wait for Google: the sending happens in the background, nobody waits for it. */
    val timeout: Duration = DEFAULT_TIMEOUT,
    /**
     * Whether to ask for the consent again before Google ends the access, 7 days after the consent, as it does while
     * the OAuth app is in "Testing". To turn off for an instance whose OAuth app is published: its access does not end.
     */
    val renewConsent: Boolean = true,
) {
    private companion object {
        val DEFAULT_TIMEOUT: Duration = Duration.ofSeconds(10)
    }
}
