package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.feature.appointment.AppointmentFields
import com.gbetton.ramonage.feature.appointment.AppointmentStore
import com.gbetton.ramonage.feature.availability.Availability
import com.gbetton.ramonage.feature.availability.OfferedMonth
import com.gbetton.ramonage.feature.availability.OfferedSlot
import com.gbetton.ramonage.feature.services.ServiceDurationSettings
import com.gbetton.ramonage.feature.services.ServiceKind
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionOperations
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.YearMonth
import java.util.UUID

/** A request as its customer sees it, its slots in order of preference. */
data class ShownRequest(
    val state: RequestState,
    val services: Set<ServiceKind>,
    val slots: List<OfferedSlot>,
    val message: String?,
)

/** Whether a slot asked for can still be given to the customer. */
enum class RequestedSlotState {
    FREE,

    /** An appointment is now over it, even in part. */
    TAKEN,

    /** It has already started. */
    PAST,
}

data class RequestedSlot(
    val slot: OfferedSlot,
    val state: RequestedSlotState,
)

/** A waiting request as the administrators see it, its slots in order of preference. */
data class RequestToAnswer(
    val waiting: WaitingAppointmentRequest,
    /** How long the services take now, all together. */
    val durationMinutes: Int,
    val slots: List<RequestedSlot>,
)

/** Published once a customer asked for an appointment, in the same transaction, for what tells the administrators. */
data object AppointmentRequested

/** The appointments that the customers ask for. A request takes nothing in the agenda. */
@Component
class AppointmentRequests(
    private val store: AppointmentRequestStore,
    private val availability: Availability,
    private val durations: ServiceDurationSettings,
    private val appointments: AppointmentStore,
    private val events: ApplicationEventPublisher,
    private val transactions: TransactionOperations,
) {
    // Replaced by the tests, to fix the time.
    internal var clock: Clock = Clock.systemUTC()

    /**
     * When the customer can ask for an appointment for the [services], in the [month] or else in the first one with a
     * slot: a slot already asked for by another stays.
     */
    fun offeredTo(
        customerId: UUID,
        services: Set<ServiceKind>,
        month: YearMonth?,
    ): OfferedMonth = availability.offeredTo(customerId, durations.get().of(services), month)

    /**
     * Sends the request of the customer, if its slots are still offered and no other request of theirs waits. Trims
     * the message, and drops it when empty.
     */
    fun send(
        customerId: UUID,
        request: AppointmentRequest,
    ) {
        val message = request.message?.trim()?.takeIf { it.isNotEmpty() }
        // Before the transaction: it may wait for the routing service, and would keep a database connection meanwhile.
        if (!availability.areOfferedTo(customerId, durations.get().of(request.services), request.slots)) {
            throw SlotNotOfferedException()
        }
        transactions.executeWithoutResult {
            if (!store.insert(customerId, request.copy(message = message))) throw RequestAlreadyWaitingException()
            events.publishEvent(AppointmentRequested)
        }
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

    /** All the requests that the customer sent, whatever became of them, the last one first. */
    fun sentBy(customerId: UUID): List<SentAppointmentRequest> = store.findByCustomer(customerId)

    /**
     * The requests that wait for an answer, the oldest first. A slot in an absence stays free: an administrator can
     * book it.
     */
    fun toAnswer(): List<RequestToAnswer> {
        val current = durations.get()
        val now = clock.instant()
        val asked =
            store.findWaiting().map { waiting ->
                val minutes = current.of(waiting.request.services)
                Triple(waiting, minutes, waiting.request.slots.map { OfferedSlot(it, minutes) })
            }
        val agenda = appointmentsAround(asked.flatMap { (_, _, slots) -> slots }.filter { it.startsAt.isAfter(now) })
        return asked.map { (waiting, minutes, slots) ->
            RequestToAnswer(waiting, minutes, slots.map { RequestedSlot(it, stateOf(it, now, agenda)) })
        }
    }

    /** Every appointment that may be over one of the [slots], read at once. */
    private fun appointmentsAround(slots: List<OfferedSlot>): List<AppointmentFields> {
        if (slots.isEmpty()) return emptyList()
        return appointments
            .findBetween(slots.minOf { it.startsAt }.minus(LONGEST_APPOINTMENT), slots.maxOf { it.endsAt })
            .map { it.fields }
    }

    private fun stateOf(
        slot: OfferedSlot,
        now: Instant,
        agenda: List<AppointmentFields>,
    ): RequestedSlotState =
        when {
            !slot.startsAt.isAfter(now) -> RequestedSlotState.PAST
            agenda.any { it.startsAt < slot.endsAt && it.endsAt > slot.startsAt } -> RequestedSlotState.TAKEN
            else -> RequestedSlotState.FREE
        }

    private companion object {
        /** As the database checks: one that started before that has ended. */
        val LONGEST_APPOINTMENT: Duration = Duration.ofDays(1)
    }
}

class SlotNotOfferedException : RuntimeException("One of the slots is not free any more")

class RequestAnsweredException : RuntimeException("The request was answered before it was cancelled")

class RequestAlreadyWaitingException : RuntimeException("Another request of the customer waits for an answer")
