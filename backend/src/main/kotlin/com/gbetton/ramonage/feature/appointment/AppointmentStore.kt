package com.gbetton.ramonage.feature.appointment

import com.gbetton.ramonage.feature.services.ServiceKind
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** The details of an appointment, valid and in their stored form. */
data class AppointmentFields(
    val customerId: UUID,
    val startsAt: Instant,
    val durationMinutes: Int,
    val notes: String?,
    /** What it is for, at least one service. */
    val services: Set<ServiceKind> = setOf(ServiceKind.CHIMNEY_SWEEPING),
) {
    val endsAt: Instant get() = startsAt.plus(Duration.ofMinutes(durationMinutes.toLong()))
}

/** The customer of an appointment, with what the agenda shows of it. */
data class AppointmentCustomer(
    val id: UUID,
    val firstName: String?,
    val lastName: String,
    val phone: String,
    val address: String,
    /** Whether an email can tell them that the appointment is cancelled or moved. */
    val hasEmail: Boolean,
)

data class StoredAppointment(
    val id: UUID,
    val fields: AppointmentFields,
    val customer: AppointmentCustomer,
)

/** When an appointment starts, and which one it is. */
data class AppointmentDate(
    val id: UUID,
    val startsAt: Instant,
)

/** The next appointment of a customer and its most recent one, each null when there is none. */
data class AppointmentDates(
    val next: AppointmentDate?,
    val last: AppointmentDate?,
    /** The first one that is not over, in progress or to come: the address of the customer cannot change until then. */
    val planned: AppointmentDate?,
)

/** The appointments that a customer is told about: one is past only once it has ended. */
data class CustomerVisits(
    /** Null when there is none. */
    val next: StoredAppointment?,
    /** The most recent first. */
    val past: List<StoredAppointment>,
) {
    /** The most recent past one, null when there is none. */
    val last: StoredAppointment? get() = past.firstOrNull()
}

/** Where the appointments are kept. */
interface AppointmentStore {
    /** The appointments that start from [from], included, to [to], excluded, sorted by start. */
    fun findBetween(
        from: Instant,
        to: Instant,
    ): List<StoredAppointment>

    fun customerExists(customerId: UUID): Boolean

    /** The appointments of the customer, the most recent first. */
    fun findByCustomer(customerId: UUID): List<StoredAppointment>

    /**
     * The first appointment of the customer that starts from [at] on, the last that started before, and the first that
     * ends after.
     */
    fun datesOf(
        customerId: UUID,
        at: Instant,
    ): AppointmentDates

    /**
     * Keeps the other writers out until the end of the transaction, so that two appointments checked at the same time
     * cannot both be stored over the same slot.
     */
    fun lockForChanges()

    fun find(id: UUID): StoredAppointment?

    /** Whether an appointment other than [except] overlaps the period from [from], included, to [to], excluded. */
    fun overlaps(
        from: Instant,
        to: Instant,
        except: UUID?,
    ): Boolean

    fun insert(
        fields: AppointmentFields,
        by: String,
    ): StoredAppointment

    /** Replaces the details of the appointment, and returns it, or null if it is not there. */
    fun update(
        id: UUID,
        fields: AppointmentFields,
        by: String,
    ): StoredAppointment?

    /** Removes the appointment, and returns it as it was, or null if it was not there. */
    fun delete(id: UUID): StoredAppointment?
}
