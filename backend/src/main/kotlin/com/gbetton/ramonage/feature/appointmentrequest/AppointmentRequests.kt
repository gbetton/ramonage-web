package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.feature.availability.Availability
import com.gbetton.ramonage.feature.availability.OfferedDay
import com.gbetton.ramonage.feature.services.ServiceDurationSettings
import com.gbetton.ramonage.feature.services.ServiceKind
import org.springframework.stereotype.Component
import java.util.UUID

/** The appointments that the customers ask for. A request takes nothing in the agenda. */
@Component
class AppointmentRequests(
    private val store: AppointmentRequestStore,
    private val availability: Availability,
    private val durations: ServiceDurationSettings,
) {
    /** When a customer can ask for an appointment for the [services]: a slot already asked for by another stays. */
    fun offeredFor(services: Set<ServiceKind>): List<OfferedDay> = availability.offered(durations.get().of(services))

    /** Sends the request of the customer, if its slots are still offered and no other request of theirs waits. */
    fun send(
        customerId: UUID,
        request: AppointmentRequest,
    ) {
        val offered = offeredFor(request.services).flatMapTo(mutableSetOf()) { it.starts }
        if (!offered.containsAll(request.slots)) throw SlotNotOfferedException()
        if (!store.insert(customerId, request)) throw RequestAlreadyWaitingException()
    }

    /** The last request of the customer, while it waits or once refused; an accepted one is an appointment. */
    fun shownTo(customerId: UUID): StoredAppointmentRequest? =
        store.findLatest(customerId)?.takeIf { it.state == RequestState.WAITING || it.state == RequestState.REFUSED }
}

class SlotNotOfferedException : RuntimeException("The slot is not free any more")

class RequestAlreadyWaitingException : RuntimeException("Another request of the customer waits for an answer")
