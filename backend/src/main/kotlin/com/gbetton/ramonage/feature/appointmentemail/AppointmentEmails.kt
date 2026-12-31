package com.gbetton.ramonage.feature.appointmentemail

import com.gbetton.ramonage.feature.appointment.VisitText
import com.gbetton.ramonage.feature.email.CustomerEmails
import com.gbetton.ramonage.feature.email.EmailMessage
import com.gbetton.ramonage.feature.email.EmailWriter
import com.gbetton.ramonage.feature.history.AppointmentTime
import com.gbetton.ramonage.feature.history.ChangeLog
import org.springframework.stereotype.Component
import java.time.Duration
import java.time.Instant
import java.util.UUID

private const val TEXTS = "appointment.email"

/** Tells a customer that their appointment is cancelled, with a link to ask for another slot. */
@Component
class AppointmentCancelledEmail(
    private val emails: CustomerEmails,
    private val changes: ChangeLog,
) : EmailWriter {
    override val kind = KIND
    private val texts = emails.textsOf(TEXTS)

    override fun write(
        customerId: UUID,
        changeId: Long?,
    ): EmailMessage? {
        val address = emails.addressOf(customerId)
        // Before the change when the appointment was given to someone else, or as it was when deleted.
        val visit = changeId?.let(changes::find)?.let { it.previousTime ?: it.time }
        if (address == null || visit == null) return null
        return EmailMessage(
            address,
            texts.text("cancelled.subject", VisitText.day(visit.startsAt), VisitText.time(visit.startsAt)),
            texts.text(
                "cancelled.text",
                VisitText.date(visit.startsAt),
                VisitText.time(visit.startsAt),
                VisitText.time(visit.endsAt),
                emails.linkTo(CustomerEmails.REQUEST_PAGE)?.let { texts.text("cancelled.request", it) }.orEmpty(),
                texts.contact("cancelled"),
            ),
        )
    }

    companion object {
        const val KIND = "appointment-cancelled"
    }
}

/** Tells a customer that their appointment is moved: when it is now, and when it was. */
@Component
class AppointmentMovedEmail(
    private val emails: CustomerEmails,
    private val changes: ChangeLog,
) : EmailWriter {
    override val kind = KIND
    private val texts = emails.textsOf(TEXTS)

    /** The dates of this move, even when another one followed: it has an email of its own. */
    override fun write(
        customerId: UUID,
        changeId: Long?,
    ): EmailMessage? {
        val address = emails.addressOf(customerId)
        val change = changeId?.let(changes::find)
        val now = change?.time
        val before = change?.previousTime
        if (address == null || now == null || before == null) return null
        return EmailMessage(
            address,
            texts.text("moved.subject", VisitText.day(now.startsAt), VisitText.time(now.startsAt)),
            texts.text(
                "moved.text",
                VisitText.date(now.startsAt),
                VisitText.time(now.startsAt),
                VisitText.time(now.endsAt),
                VisitText.date(before.startsAt),
                VisitText.time(before.startsAt),
                VisitText.time(before.endsAt),
                emails.linkTo(CustomerEmails.SPACE_PAGE)?.let { texts.text("moved.space", it) }.orEmpty(),
                texts.contact("moved"),
            ),
        )
    }

    companion object {
        const val KIND = "appointment-moved"
    }
}

private val AppointmentTime.endsAt: Instant get() = startsAt.plus(Duration.ofMinutes(durationMinutes.toLong()))
