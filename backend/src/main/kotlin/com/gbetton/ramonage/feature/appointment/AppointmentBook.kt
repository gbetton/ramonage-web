package com.gbetton.ramonage.feature.appointment

import com.gbetton.ramonage.feature.customer.UnknownCustomerException
import com.gbetton.ramonage.feature.services.ServiceKind
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/** The details of an appointment, as typed. */
data class AppointmentInput(
    val customerId: UUID,
    val startsAt: Instant,
    val durationMinutes: Int,
    val notes: String?,
    /** What it is for, or null when not told: chimney sweeping for a new appointment, else its services stay. */
    val services: Set<ServiceKind>? = null,
)

/** Manages the appointments: checks their details before storing them, and keeps each change in the history. */
@Component
class AppointmentBook(
    private val store: AppointmentStore,
    private val changes: AppointmentChanges,
) {
    // Replaced by the tests, to fix the time.
    internal var clock: Clock = Clock.systemUTC()

    /** The next appointment of the customer, its most recent one, the one in progress included, and the planned one. */
    fun datesOf(customerId: UUID): AppointmentDates {
        if (!store.customerExists(customerId)) throw UnknownCustomerException(customerId)
        return store.datesOf(customerId, clock.instant())
    }

    /**
     * The visits to tell the customer about. Unlike in [datesOf], the one in progress is still the next one: the
     * customer may be waiting for it.
     */
    fun visitsOf(customerId: UUID): CustomerVisits {
        val now = clock.instant()
        // The most recent first: the upcoming ones, then the past ones.
        val (upcoming, past) = ofCustomer(customerId).partition { it.fields.endsAt > now }
        return CustomerVisits(next = upcoming.lastOrNull(), last = past.firstOrNull())
    }

    /** The appointments of the customer, past and upcoming, the most recent first. */
    fun ofCustomer(customerId: UUID): List<StoredAppointment> {
        if (!store.customerExists(customerId)) throw UnknownCustomerException(customerId)
        return store.findByCustomer(customerId)
    }

    /** The appointments that start in the period, at most [MAX_PERIOD] long. */
    fun between(
        from: Instant,
        to: Instant,
    ): List<StoredAppointment> {
        checkPeriod(from, to)
        return store.findBetween(from, to)
    }

    /** Adds an appointment, on behalf of the signed-in administrator [by], if its slot is free. */
    @Transactional
    fun create(
        input: AppointmentInput,
        by: String,
    ): StoredAppointment {
        val fields = validate(input)
        store.lockForChanges()
        return store.insert(free(fields, except = null), by).also { changes.created(it, by) }
    }

    /** Replaces the details of an appointment, on behalf of the signed-in administrator [by], if its slot is free. */
    @Transactional
    fun update(
        id: UUID,
        input: AppointmentInput,
        by: String,
    ): StoredAppointment {
        val valid = validate(input)
        store.lockForChanges()
        // An unknown appointment is told as such, whatever its new slot.
        val previous = store.find(id) ?: throw UnknownAppointmentException(id)
        val fields = if (input.services == null) valid.copy(services = previous.fields.services) else valid
        val updated = store.update(id, free(fields, except = id), by) ?: throw UnknownAppointmentException(id)
        changes.updated(updated, previous.fields, by)
        return updated
    }

    /** The fields, if no other appointment overlaps them; the store must be locked, so that it stays true. */
    private fun free(
        fields: AppointmentFields,
        except: UUID?,
    ): AppointmentFields {
        if (store.overlaps(fields.startsAt, fields.endsAt, except)) throw AppointmentConflictException()
        return fields
    }

    /** Deletes an appointment, on behalf of the signed-in administrator [by]. */
    @Transactional
    fun delete(
        id: UUID,
        by: String,
    ) {
        val deleted = store.delete(id) ?: throw UnknownAppointmentException(id)
        changes.deleted(deleted, by)
    }

    /**
     * Trims the notes and drops them when empty; the customer must exist. The appointment fills slots of 30 minutes,
     * on the hour or the half hour, and ends on the day it starts, in the time of France, as the agenda shows it.
     */
    fun validate(input: AppointmentInput): AppointmentFields {
        val fields =
            AppointmentFields(
                customerId = input.customerId,
                startsAt = input.startsAt,
                durationMinutes = input.durationMinutes,
                notes = input.notes?.trim()?.takeIf { it.isNotEmpty() },
                services = input.services ?: setOf(ServiceKind.CHIMNEY_SWEEPING),
            )
        val invalid =
            listOfNotNull(
                "startsAt".takeIf { fields.startsAt.epochSecond % SLOT_SECONDS != 0L || fields.startsAt.nano != 0 },
                "durationMinutes".takeIf {
                    fields.durationMinutes !in SLOT_MINUTES..MAX_DURATION_MINUTES ||
                        fields.durationMinutes % SLOT_MINUTES != 0 ||
                        !endsTheSameDay(fields)
                },
                "notes".takeIf { (fields.notes?.length ?: 0) > MAX_NOTES_LENGTH },
                "services".takeIf { fields.services.isEmpty() },
                "customerId".takeIf { !store.customerExists(fields.customerId) },
            )
        if (invalid.isNotEmpty()) {
            throw InvalidAppointmentException(invalid.joinToString())
        }
        return fields
    }

    private fun endsTheSameDay(fields: AppointmentFields): Boolean {
        val start = fields.startsAt.atZone(FRANCE)
        return start.plusMinutes(fields.durationMinutes.toLong()).toLocalDate() == start.toLocalDate()
    }

    private companion object {
        // From 0 h 00 to 23 h 30 at most, since an appointment ends the day it starts.
        const val MAX_DURATION_MINUTES = 24 * 60 - 30

        const val SLOT_MINUTES = 30

        // Every time zone in use in France is a whole number of hours from UTC: a slot in UTC is one in Paris too.
        const val SLOT_SECONDS = SLOT_MINUTES * 60L
        const val MAX_NOTES_LENGTH = 2000
    }
}

/** The users' time zone, which decides what a day is. */
internal val FRANCE: ZoneId = ZoneId.of("Europe/Paris")

// A month of weeks, as the agenda shows one week at a time.
private const val MAX_PERIOD_DAYS = 31L
private val MAX_PERIOD: Duration = Duration.ofDays(MAX_PERIOD_DAYS)

/** Throws when the period asked for the agenda is empty, or longer than [MAX_PERIOD]. */
internal fun checkPeriod(
    from: Instant,
    to: Instant,
) {
    if (!from.isBefore(to) || Duration.between(from, to) > MAX_PERIOD) {
        throw InvalidAppointmentException("period")
    }
}

class InvalidAppointmentException(
    fields: String,
) : RuntimeException("Not valid: $fields")

class AppointmentConflictException : RuntimeException("The appointment overlaps another one")

class UnknownAppointmentException(
    id: UUID,
) : RuntimeException("There is no appointment $id")
