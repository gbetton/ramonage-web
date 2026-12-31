package com.gbetton.ramonage.feature.appointment

import java.time.Instant
import java.util.UUID

/** An [AppointmentStore] in memory, with the customers it knows. */
class InMemoryAppointmentStore(
    vararg customers: AppointmentCustomer,
) : AppointmentStore {
    private val customers = customers.associateBy { it.id }
    private val appointments = linkedMapOf<UUID, StoredAppointment>()

    override fun findBetween(
        from: Instant,
        to: Instant,
    ): List<StoredAppointment> =
        appointments.values
            .filter { !it.fields.startsAt.isBefore(from) && it.fields.startsAt.isBefore(to) }
            .sortedBy { it.fields.startsAt }

    override fun customerExists(customerId: UUID): Boolean = customerId in customers

    override fun findByCustomer(customerId: UUID): List<StoredAppointment> =
        appointments.values.filter { it.fields.customerId == customerId }.sortedByDescending { it.fields.startsAt }

    override fun datesOf(
        customerId: UUID,
        at: Instant,
    ): AppointmentDates {
        val sorted = findByCustomer(customerId).reversed()
        return AppointmentDates(
            next = sorted.firstOrNull { !it.fields.startsAt.isBefore(at) }?.date(),
            last = sorted.lastOrNull { it.fields.startsAt.isBefore(at) }?.date(),
            planned = sorted.firstOrNull { it.fields.endsAt.isAfter(at) }?.date(),
        )
    }

    override fun lockForChanges() {
        // A single thread uses it: nothing to lock.
    }

    override fun find(id: UUID): StoredAppointment? = appointments[id]

    override fun overlaps(
        from: Instant,
        to: Instant,
        except: UUID?,
    ): Boolean =
        appointments.values.any {
            it.id != except &&
                it.fields.startsAt.isBefore(to) &&
                it.fields.startsAt
                    .plusSeconds(it.fields.durationMinutes * 60L)
                    .isAfter(from)
        }

    override fun insert(
        fields: AppointmentFields,
        by: String,
    ): StoredAppointment = stored(UUID.randomUUID(), fields)

    override fun update(
        id: UUID,
        fields: AppointmentFields,
        by: String,
    ): StoredAppointment? = if (id in appointments) stored(id, fields) else null

    override fun delete(id: UUID): StoredAppointment? = appointments.remove(id)

    private fun stored(
        id: UUID,
        fields: AppointmentFields,
    ) = StoredAppointment(id, fields, customers.getValue(fields.customerId)).also { appointments[id] = it }
}

private fun StoredAppointment.date() = AppointmentDate(id, fields.startsAt)

/** A made-up customer, as an appointment shows it. */
val camilleCustomer =
    AppointmentCustomer(
        id = UUID.fromString("00000000-0000-0000-0000-000000000001"),
        firstName = "Camille",
        lastName = "Durand",
        phone = "06 12 34 56 78",
        address = "12 Rue des Lilas 74000 Annecy",
        hasEmail = true,
    )

/** Another made-up customer. */
val paulCustomer =
    AppointmentCustomer(
        id = UUID.fromString("00000000-0000-0000-0000-000000000002"),
        firstName = "Paul",
        lastName = "Lefèvre",
        phone = "06 98 76 54 32",
        address = "3 Avenue de Genève 74000 Annecy",
        hasEmail = false,
    )
