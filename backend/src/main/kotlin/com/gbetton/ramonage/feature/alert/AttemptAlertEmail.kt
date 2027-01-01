package com.gbetton.ramonage.feature.alert

import com.gbetton.ramonage.feature.customer.CustomerStore
import com.gbetton.ramonage.feature.customer.fullName
import com.gbetton.ramonage.feature.email.EmailMessage
import com.gbetton.ramonage.feature.email.EmailProperties
import org.springframework.context.MessageSource
import org.springframework.stereotype.Component
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/** Tells an administrator what is attempted, when, from which address, and by which customer if one is signed in. */
@Component
class AttemptAlertEmail(
    private val customers: CustomerStore,
    private val properties: EmailProperties,
    private val texts: MessageSource,
) {
    fun write(alert: QueuedAlert): EmailMessage {
        val (attempt, client, customerId) = alert.repeated
        return EmailMessage(
            alert.adminEmail,
            text("subject"),
            text(
                "text",
                text("attempt.${attempt.value}"),
                TIME.format(alert.attemptedAt.atZone(FRANCE)),
                client,
                customerId?.let(::customer) ?: text("nobody"),
            ),
        )
    }

    /** The name of the customer and the address of their record; null when they were deleted meanwhile. */
    private fun customer(id: UUID): String? =
        customers.find(id)?.let { "${it.fields.fullName()}\n${properties.linkTo("$CUSTOMERS_PAGE/$id")}" }

    /** The text of messages.properties, with its [values]. */
    private fun text(
        key: String,
        vararg values: Any,
    ): String = texts.getMessage("attemptAlert.$key", values, Locale.FRENCH)

    private companion object {
        /** The front end has the same address (customerPaths.ts). */
        const val CUSTOMERS_PAGE = "/clients"
        val FRANCE: ZoneId = ZoneId.of("Europe/Paris")
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM uuuu 'à' H 'h' mm", Locale.FRENCH)
    }
}
