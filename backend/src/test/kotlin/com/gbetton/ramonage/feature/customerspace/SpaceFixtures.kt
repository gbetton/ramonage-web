package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.feature.appointment.AppointmentCustomer
import com.gbetton.ramonage.feature.appointment.AppointmentFields
import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.services.ServiceKind
import java.time.Instant
import java.util.UUID

/** An appointment of the made-up customer, with notes that they must not see. */
internal fun appointmentOf(
    customerId: UUID,
    startsAt: String,
    services: Set<ServiceKind> = setOf(ServiceKind.CHIMNEY_SWEEPING),
) = StoredAppointment(
    id = UUID.randomUUID(),
    fields = AppointmentFields(customerId, Instant.parse(startsAt), 60, "Prévoir l'échelle", services),
    customer = AppointmentCustomer(customerId, "Camille", "Durand", "06 39 98 45 67", "Annecy", hasEmail = true),
)
