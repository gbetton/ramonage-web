package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.feature.availability.Availability
import com.gbetton.ramonage.feature.availability.OfferedDay
import com.gbetton.ramonage.feature.availability.OfferedSlot
import com.gbetton.ramonage.feature.services.ServiceDurationSettings
import com.gbetton.ramonage.feature.services.ServiceKind
import org.springframework.stereotype.Component
import java.util.UUID

/** A request as its customer sees it, its slots in order of preference. */
data class ShownRequest(
    val state: RequestState,
    val services: Set<ServiceKind>,
    val slots: List<OfferedSlot>,
    val message: String?,
)

/** The appointments that the customers ask for. A request takes nothing in the agenda. */
@Component
class AppointmentRequests(
    private val store: AppointmentRequestStore,
    private val availability: Availability,
    private val durations: ServiceDurationSettings,
) {
    /** When a customer can ask for an appointment for the [services]: a slot already asked for by another stays. */
    fun offeredFor(services: Set<ServiceKind>): List<OfferedDay> = availability.offered(durations.get().of(services))

    /**
     * Sends the request of the customer, if its slots are still offered and no other request of theirs waits. Trims
     * the message, and drops it when empty.
     */
    fun send(
        customerId: UUID,
        request: AppointmentRequest,
    ) {
        val message = request.message?.trim()?.takeIf { it.isNotEmpty() }
        val offered = offeredFor(request.services).flatMap { it.slots }.mapTo(mutableSetOf()) { it.startsAt }
        if (!offered.containsAll(request.slots)) throw SlotNotOfferedException()
        if (!store.insert(customerId, request.copy(message = message))) throw RequestAlreadyWaitingException()
    }

    /** Cancels the waiting request of the customer, unless it was answered meanwhile. */
    fun cancel(customerId: UUID) {
        if (store.cancel(customerId)) return
        val latest = store.findLatest(customerId)?.state
        if (latest == RequestState.ACCEPTED || latest == RequestState.REFUSED) throw RequestAnsweredException()
    }

    /**
     * The last request of the customer, while it waits or once refused; an accepted one is an appointment. Its slots
     * last as long as its services take now, like the appointment that accepting one would make.
     */
    fun shownTo(customerId: UUID): ShownRequest? =
        store
            .findLatest(customerId)
            ?.takeIf { it.state == RequestState.WAITING || it.state == RequestState.REFUSED }
            ?.let { (request, state) ->
                val minutes = durations.get().of(request.services)
                ShownRequest(
                    state,
                    request.services,
                    request.slots.map { OfferedSlot(it, minutes) },
                    request.message,
                )
            }
}

class SlotNotOfferedException : RuntimeException("One of the slots is not free any more")

class RequestAnsweredException : RuntimeException("The request was answered before it was cancelled")

class RequestAlreadyWaitingException : RuntimeException("Another request of the customer waits for an answer")
