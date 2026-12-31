package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.feature.appointment.AppointmentFields
import com.gbetton.ramonage.feature.appointment.AppointmentStore
import com.gbetton.ramonage.feature.appointment.VisitText
import com.gbetton.ramonage.feature.email.CustomerEmails
import com.gbetton.ramonage.feature.email.EmailMessage
import com.gbetton.ramonage.feature.email.EmailWriter
import org.springframework.stereotype.Component
import java.util.UUID

private const val TEXTS = "appointmentRequest.email"

/** Tells a customer that their request is accepted, and when the visit is. */
@Component
class RequestAcceptedEmail(
    private val emails: CustomerEmails,
    private val requests: AppointmentRequestStore,
    private val appointments: AppointmentStore,
) : EmailWriter {
    override val kind = KIND
    private val texts = emails.textsOf(TEXTS)

    /** The appointment as it is now, or null when it is deleted. */
    override fun write(
        customerId: UUID,
        changeId: Long?,
    ): EmailMessage? {
        val address = emails.addressOf(customerId)
        val appointment = requests.findAcceptedAppointment(customerId)?.let(appointments::find)
        if (address == null || appointment == null) return null
        return EmailMessage(address, subject(appointment.fields), text(appointment.fields))
    }

    private fun subject(visit: AppointmentFields): String =
        texts.text("accepted.subject", VisitText.day(visit.startsAt), VisitText.time(visit.startsAt))

    private fun text(visit: AppointmentFields): String {
        val services = visit.services.sorted().map { texts.text("service.${it.value}") }
        val link = emails.linkTo(CustomerEmails.SPACE_PAGE)
        return texts.text(
            "accepted.text",
            VisitText.date(visit.startsAt),
            VisitText.time(visit.startsAt),
            VisitText.time(visit.endsAt),
            services.size,
            services.joinToString(),
            if (link == null) "" else texts.text("accepted.space", link),
            texts.contact("accepted"),
        )
    }

    companion object {
        const val KIND = "appointment-request-accepted"
    }
}

/** Tells a customer that their request is refused, with a link to choose other slots. */
@Component
class RequestRefusedEmail(
    private val emails: CustomerEmails,
    private val requests: AppointmentRequestStore,
) : EmailWriter {
    override val kind = KIND
    private val texts = emails.textsOf(TEXTS)

    /** Null once another request is sent, or while the customer space, where the link leads, is closed. */
    override fun write(
        customerId: UUID,
        changeId: Long?,
    ): EmailMessage? {
        val address = emails.addressOf(customerId)
        val refused = requests.findLatest(customerId)?.takeIf { it.state == RequestState.REFUSED }
        val link = emails.linkTo(CustomerEmails.REQUEST_PAGE)
        if (address == null || refused == null || link == null) return null
        return EmailMessage(
            address,
            texts.text("refused.subject"),
            texts.text("refused.text", refused.request.slots.size, link, texts.contact("refused")),
        )
    }

    companion object {
        const val KIND = "appointment-request-refused"
    }
}
