package com.gbetton.ramonage.feature.appointment

import com.gbetton.ramonage.feature.customer.CustomerDeleting
import com.gbetton.ramonage.feature.customer.fullName
import com.gbetton.ramonage.feature.history.AppointmentTime
import com.gbetton.ramonage.feature.history.Change
import com.gbetton.ramonage.feature.history.ChangeAction
import com.gbetton.ramonage.feature.history.ChangeLog
import com.gbetton.ramonage.feature.history.ChangeSubject
import com.gbetton.ramonage.feature.history.ChangedField
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/** Keeps each change of an appointment in the history, those deleted with their customer included, and publishes it. */
@Component
class AppointmentChanges(
    private val store: AppointmentStore,
    private val changes: ChangeLog,
    private val events: ApplicationEventPublisher,
) {
    fun created(
        appointment: StoredAppointment,
        by: String,
    ) = add(appointment, ChangeAction.CREATE, by)

    /** Keeps the update of [appointment], as it is now; [previous] is its fields before. */
    fun updated(
        appointment: StoredAppointment,
        previous: AppointmentFields,
        by: String,
    ) = add(appointment, ChangeAction.UPDATE, by, previous)

    /** Keeps the deletion of [appointment], as it was. */
    fun deleted(
        appointment: StoredAppointment,
        by: String,
    ) = add(appointment, ChangeAction.DELETE, by)

    /** Keeps the deletion of the appointments that the database deletes with their customer, in its transaction. */
    @EventListener
    fun on(deleting: CustomerDeleting) {
        store.findByCustomer(deleting.customerId).forEach { deleted(it, deleting.by) }
    }

    private fun add(
        appointment: StoredAppointment,
        action: ChangeAction,
        by: String,
        previous: AppointmentFields? = null,
    ) {
        val fields = appointment.fields
        val changeId =
            changes.add(
                Change(
                    subject = ChangeSubject.APPOINTMENT,
                    recordId = appointment.id,
                    customerId = fields.customerId,
                    customerName = fullName(appointment.customer.firstName, appointment.customer.lastName),
                    action = action,
                    changedFields = previous?.let { fields.changedFrom(it) } ?: emptySet(),
                    time = fields.time(),
                    previousTime = previous?.time(),
                    by = by,
                ),
            )
        val deleted = action == ChangeAction.DELETE
        events.publishEvent(
            AppointmentChanged(
                appointmentId = appointment.id,
                customerId = fields.customerId,
                by = by,
                changeId = changeId,
                before = if (deleted) fields else previous,
                after = if (deleted) null else fields,
            ),
        )
    }
}

private fun AppointmentFields.time() = AppointmentTime(startsAt, durationMinutes)

/** The fields that differ from [previous]. */
private fun AppointmentFields.changedFrom(previous: AppointmentFields): Set<ChangedField> =
    listOfNotNull(
        ChangedField.CUSTOMER.takeIf { customerId != previous.customerId },
        ChangedField.STARTS_AT.takeIf { startsAt != previous.startsAt },
        ChangedField.DURATION_MINUTES.takeIf { durationMinutes != previous.durationMinutes },
        ChangedField.SERVICES.takeIf { services != previous.services },
        ChangedField.NOTES.takeIf { notes != previous.notes },
    ).toSet()
