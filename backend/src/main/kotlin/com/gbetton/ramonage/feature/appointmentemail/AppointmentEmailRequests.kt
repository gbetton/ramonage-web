package com.gbetton.ramonage.feature.appointmentemail

import com.gbetton.ramonage.feature.appointment.AppointmentChanged
import com.gbetton.ramonage.feature.appointment.AppointmentFields
import com.gbetton.ramonage.feature.email.EmailQueue
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import java.time.Clock

/**
 * Has an email sent to the customer whose upcoming appointment is cancelled or moved, whoever made it and from
 * whichever app. A change of the duration, the services or the notes alone is not told: the customer is expected at the
 * same time.
 */
@Component
class AppointmentEmailRequests(
    private val emails: EmailQueue,
) {
    // Replaced by the tests, to fix the time.
    internal var clock: Clock = Clock.systemUTC()

    // In the transaction of the change: rolled back with it, and deleted with the customer when they are.
    @EventListener
    fun on(change: AppointmentChanged) {
        val before = change.before?.takeIf { isUpcoming(it) } ?: return
        val after = change.after
        if (after == null || after.customerId != before.customerId) {
            // Given to someone else, the appointment is cancelled for the customer who had it.
            emails.add(AppointmentCancelledEmail.KIND, before.customerId, change.changeId)
        } else if (after.startsAt != before.startsAt && isUpcoming(after)) {
            // Not when moved to the past, which corrects the agenda.
            emails.add(AppointmentMovedEmail.KIND, before.customerId, change.changeId)
        }
    }

    private fun isUpcoming(visit: AppointmentFields) = visit.startsAt.isAfter(clock.instant())
}
