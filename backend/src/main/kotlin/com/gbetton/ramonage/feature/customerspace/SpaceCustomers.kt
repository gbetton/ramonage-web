package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.api.model.SpaceAppointment
import com.gbetton.ramonage.api.model.SpaceAppointmentRequest
import com.gbetton.ramonage.api.model.SpaceCustomer
import com.gbetton.ramonage.api.model.SpaceSlot
import com.gbetton.ramonage.feature.appointment.AppointmentBook
import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.appointmentrequest.AppointmentRequests
import com.gbetton.ramonage.feature.appointmentrequest.ShownRequest
import com.gbetton.ramonage.feature.availability.OfferedSlot
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.gbetton.ramonage.feature.customer.toHeatingSystemTypes
import com.gbetton.ramonage.feature.customer.toInsertTypes
import com.gbetton.ramonage.feature.services.toApi
import org.springframework.stereotype.Component
import java.time.ZoneOffset
import java.util.UUID

/** Everything the customer space shows of a customer, and nothing else of their record. */
@Component
class SpaceCustomers(
    private val appointments: AppointmentBook,
    private val requests: AppointmentRequests,
) {
    fun of(stored: StoredCustomer): SpaceCustomer {
        val customer = stored.fields
        val visits = appointments.visitsOf(stored.id)
        return SpaceCustomer(
            firstName = customer.firstName,
            lastName = customer.lastName,
            phone = customer.phone,
            email = customer.email,
            address = customer.address,
            inserts = customer.inserts.toInsertTypes(),
            fluePipe = customer.fluePipe,
            heatingSystems = customer.heatingSystems.toHeatingSystemTypes(),
            nextAppointment = visits.next?.toSpace(),
            lastAppointment = visits.last?.toSpace(),
            appointmentRequest = requests.shownTo(stored.id)?.toSpace(),
        )
    }

    /** The appointments of the customer that have ended, the most recent first. */
    fun pastAppointmentsOf(customerId: UUID): List<SpaceAppointment> =
        appointments.visitsOf(customerId).past.map { it.toSpace() }
}

private fun StoredAppointment.toSpace() =
    SpaceAppointment(startsAt = fields.startsAt.atOffset(ZoneOffset.UTC), services = fields.services.toApi())

private fun ShownRequest.toSpace() =
    SpaceAppointmentRequest(
        state = SpaceAppointmentRequest.State.forValue(state.value),
        services = services.toApi(),
        slots = slots.map { it.toSpace() },
        message = message,
    )

/** The slot, and nothing of what takes the others. */
internal fun OfferedSlot.toSpace() =
    SpaceSlot(startsAt = startsAt.atOffset(ZoneOffset.UTC), endsAt = endsAt.atOffset(ZoneOffset.UTC))
