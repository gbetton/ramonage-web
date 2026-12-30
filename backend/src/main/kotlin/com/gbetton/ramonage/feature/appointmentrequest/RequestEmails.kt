package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.feature.appointment.AppointmentFields
import com.gbetton.ramonage.feature.appointment.AppointmentStore
import com.gbetton.ramonage.feature.appointment.FRANCE
import com.gbetton.ramonage.feature.auth.CustomerAccounts
import com.gbetton.ramonage.feature.company.CompanySettingsStore
import com.gbetton.ramonage.feature.customer.CustomerStore
import com.gbetton.ramonage.feature.email.EmailMessage
import com.gbetton.ramonage.feature.email.EmailProperties
import com.gbetton.ramonage.feature.email.EmailWriter
import org.springframework.context.MessageSource
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/** What the emails that answer the appointment requests share. */
@Component
class RequestEmails(
    private val customers: CustomerStore,
    private val accounts: CustomerAccounts,
    private val company: CompanySettingsStore,
    private val properties: EmailProperties,
    private val texts: MessageSource,
) {
    /** Where to write to the customer; null when their record lost its address since. */
    fun addressOf(customerId: UUID): String? = customers.find(customerId)?.fields?.email

    /** Where a [page] of the customer space is; null while it is closed. */
    fun linkTo(page: String): String? = if (accounts.areOpen()) properties.linkTo(page).toString() else null

    /** How to write to the company, at the end of the email [name]. */
    fun contact(name: String): String =
        company.find().email?.let { text("$name.contactAt", it) } ?: text("$name.contact")

    /** The text of messages.properties, with its [values]. */
    fun text(
        key: String,
        vararg values: Any,
    ): String = texts.getMessage("appointmentRequest.email.$key", values, Locale.FRENCH)
}

/** Tells a customer that their request is accepted, and when the visit is. */
@Component
class RequestAcceptedEmail(
    private val emails: RequestEmails,
    private val requests: AppointmentRequestStore,
    private val appointments: AppointmentStore,
) : EmailWriter {
    override val kind = KIND

    /** The appointment as it is now, or null when it is deleted. */
    override fun write(customerId: UUID): EmailMessage? {
        val address = emails.addressOf(customerId)
        val appointment = requests.findAcceptedAppointment(customerId)?.let(appointments::find)
        if (address == null || appointment == null) return null
        return EmailMessage(address, subject(appointment.fields), text(appointment.fields))
    }

    private fun subject(visit: AppointmentFields): String =
        emails.text("accepted.subject", DAY.format(visit.startsAt.atZone(FRANCE)), timeOf(visit.startsAt))

    private fun text(visit: AppointmentFields): String {
        val services = visit.services.sorted().map { emails.text("service.${it.value}") }
        val link = emails.linkTo(SPACE_PAGE)
        return emails.text(
            "accepted.text",
            DATE.format(visit.startsAt.atZone(FRANCE)),
            timeOf(visit.startsAt),
            timeOf(visit.endsAt),
            services.size,
            services.joinToString(),
            if (link == null) "" else emails.text("accepted.space", link),
            emails.contact("accepted"),
        )
    }

    /** "10 h", "10 h 30". */
    private fun timeOf(instant: Instant): String {
        val time = instant.atZone(FRANCE)
        return (if (time.minute == 0) HOUR else HOUR_AND_MINUTES).format(time)
    }

    companion object {
        const val KIND = "appointment-request-accepted"

        /** The front end has the same address (customerSpacePaths.ts). */
        private const val SPACE_PAGE = "/espace-client"

        private val DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)
        private val DATE = DateTimeFormatter.ofPattern("EEEE d MMMM uuuu", Locale.FRENCH)
        private val HOUR = DateTimeFormatter.ofPattern("H 'h'")
        private val HOUR_AND_MINUTES = DateTimeFormatter.ofPattern("H 'h' mm")
    }
}

/** Tells a customer that their request is refused, with a link to choose other slots. */
@Component
class RequestRefusedEmail(
    private val emails: RequestEmails,
    private val requests: AppointmentRequestStore,
) : EmailWriter {
    override val kind = KIND

    /** Null once another request is sent, or while the customer space, where the link leads, is closed. */
    override fun write(customerId: UUID): EmailMessage? {
        val address = emails.addressOf(customerId)
        val refused = requests.findLatest(customerId)?.takeIf { it.state == RequestState.REFUSED }
        val link = emails.linkTo(REQUEST_PAGE)
        if (address == null || refused == null || link == null) return null
        return EmailMessage(
            address,
            emails.text("refused.subject"),
            emails.text("refused.text", refused.request.slots.size, link, emails.contact("refused")),
        )
    }

    companion object {
        const val KIND = "appointment-request-refused"

        /** Leads to the sign-in when signed out. The front end has the same address (customerSpacePaths.ts). */
        private const val REQUEST_PAGE = "/espace-client/rendez-vous"
    }
}
