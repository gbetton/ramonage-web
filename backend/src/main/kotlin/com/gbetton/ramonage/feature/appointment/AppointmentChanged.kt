package com.gbetton.ramonage.feature.appointment

import java.util.UUID

/**
 * Published once an appointment is stored, changed or deleted, in the same transaction, for the features that follow
 * the appointments; also for those deleted with their customer.
 */
data class AppointmentChanged(
    val appointmentId: UUID,
    val customerId: UUID,
    /** The administrator who made the change. */
    val by: String,
    /** The change in the history. */
    val changeId: Long,
)
