package com.gbetton.ramonage.feature.email

import com.gbetton.ramonage.common.timedRestClient
import com.gbetton.ramonage.feature.admin.AdminDirectory
import com.gbetton.ramonage.feature.contacts.GoogleAccessTokens
import com.gbetton.ramonage.feature.contacts.SyncFailure
import com.gbetton.ramonage.feature.contacts.SyncFailureReason
import com.gbetton.ramonage.feature.contacts.callGoogle
import com.gbetton.ramonage.feature.instance.InstanceId
import com.gbetton.ramonage.feature.instance.InstanceProperties
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.util.Base64

/** The emails go through Gmail where the configuration says so; else they are only logged. */
@Configuration
class EmailConfig {
    @Bean
    fun emailSender(
        properties: EmailProperties,
        instance: InstanceProperties,
        tokens: GoogleAccessTokens,
        admins: AdminDirectory,
    ): EmailSender {
        if (properties.send) {
            // Else the links in the emails of a deployed instance would lead to the front end of a developer.
            val site = checkNotNull(properties.siteUrl) { "ramonage.email.site-url is required to send emails" }
            // The links hold a token, and go to real customers.
            check(instance.id != InstanceId.PRODUCTION || site.scheme == "https") {
                "ramonage.email.site-url must be in HTTPS on the production instance"
            }
            return GmailSender(properties, instance, tokens, admins)
        }
        // The log would then hold the addresses of real customers, and what is written to them.
        check(instance.id != InstanceId.PRODUCTION) { "ramonage.email.send is required on the production instance" }
        return LoggingSender()
    }
}

/**
 * Sends the emails from the connected Google account, through the Gmail API. Except in production, only to the
 * administrators: a test never writes to a customer. Every failure of Google is a [SyncFailure] with its reason.
 */
class GmailSender(
    private val properties: EmailProperties,
    private val instance: InstanceProperties,
    private val tokens: GoogleAccessTokens,
    private val admins: AdminDirectory,
) : EmailSender {
    private val gmail = timedRestClient(properties.gmailUrl, properties.timeout)

    override fun send(email: EmailMessage) {
        if (instance.id != InstanceId.PRODUCTION && !admins.isAdmin(email.to)) {
            log.info("Email not sent: the {} instance only writes to its administrators", instance.id.value)
            return
        }
        val mime = email.toMime(properties.sender, properties.linkTo("/"))
        val raw = Base64.getUrlEncoder().encodeToString(mime.toByteArray())
        val token = tokens.currentForEmail()
        try {
            callGoogle {
                gmail
                    .post()
                    .uri("/gmail/v1/users/me/messages/send")
                    .headers { it.setBearerAuth(token) }
                    .body(mapOf("raw" to raw))
                    .retrieve()
                    .toBodilessEntity()
            }
        } catch (failure: SyncFailure) {
            // The next attempt asks for a new token.
            if (failure.reason == SyncFailureReason.ACCESS_REVOKED) tokens.forget()
            throw failure
        }
    }

    private companion object {
        val log = LoggerFactory.getLogger(GmailSender::class.java)
    }
}

/** Writes the emails to the log instead of sending them: locally by default, where the customers are made up. */
class LoggingSender : EmailSender {
    override fun send(email: EmailMessage) {
        log.info("Email not sent, only logged here. To: {}. Subject: {}\n{}", email.to, email.subject, email.text)
    }

    private companion object {
        val log = LoggerFactory.getLogger(LoggingSender::class.java)
    }
}
