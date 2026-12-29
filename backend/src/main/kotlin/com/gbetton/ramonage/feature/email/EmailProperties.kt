package com.gbetton.ramonage.feature.email

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated
import java.net.URI
import java.time.Duration

/** How this instance sends its emails. */
@ConfigurationProperties("ramonage.email")
@Validated
data class EmailProperties(
    /**
     * The address the emails come from: the connected Google account's, or another one that this account declares in
     * Gmail ("Send mail as"). Gmail puts the account's own address in place of one that it does not know.
     */
    @field:NotBlank @field:Email val sender: String,
    /** Whether the emails are really sent: set by the deployment, or by a developer. Else they are only logged. */
    val send: Boolean = false,
    /** The Gmail API. */
    val gmailUrl: URI = URI.create("https://gmail.googleapis.com"),
    /** How long to wait for Gmail: the sending happens in the background, nobody waits for it. */
    val timeout: Duration = DEFAULT_TIMEOUT,
    /** The address of the site, for the links in the emails: required to send them. */
    val siteUrl: URI? = null,
) {
    /** Where [page] is on the site, or on the local front end when the emails are only logged. */
    fun linkTo(page: String): URI = (siteUrl ?: LOCAL_FRONT_END).resolve(page)

    private companion object {
        val LOCAL_FRONT_END: URI = URI.create("http://localhost:5173")
        val DEFAULT_TIMEOUT: Duration = Duration.ofSeconds(10)
    }
}
