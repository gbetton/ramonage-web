package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.feature.appointment.AppointmentCustomer
import com.gbetton.ramonage.feature.services.ServiceKind
import java.time.Instant
import java.util.UUID

/** What became of a request, as stored. */
enum class RequestState(
    val value: String,
) {
    WAITING("waiting"),
    ACCEPTED("accepted"),
    REFUSED("refused"),
    CANCELLED("cancelled"),
}

/** An appointment that a customer asks for: what for, when it could start, in order of preference, and a message. */
data class AppointmentRequest(
    val services: Set<ServiceKind>,
    val slots: List<Instant>,
    /** As plain text, never empty. */
    val message: String? = null,
)

data class StoredAppointmentRequest(
    val request: AppointmentRequest,
    val state: RequestState,
)

/** A request, whatever became of it, with when it was sent. */
data class SentAppointmentRequest(
    val stored: StoredAppointmentRequest,
    val sentAt: Instant,
)

/** A request, whatever became of it, with the customer who sent it. */
data class OwnedAppointmentRequest(
    val customerId: UUID,
    val stored: StoredAppointmentRequest,
)

/** What an administrator answered to a request. */
data class RequestAnswer(
    val state: RequestState,
    /** The address of the administrator. */
    val by: String,
    /** The appointment made by accepting the request. */
    val appointmentId: UUID? = null,
)

/** A request that waits for an answer, with the customer who sent it. */
data class WaitingAppointmentRequest(
    val id: UUID,
    val customer: AppointmentCustomer,
    val request: AppointmentRequest,
    val sentAt: Instant,
)

/** Where the appointment requests are kept. */
interface AppointmentRequestStore {
    /** Adds a waiting request of the customer, and tells whether it did: not when another one already waits. */
    fun insert(
        customerId: UUID,
        request: AppointmentRequest,
    ): Boolean

    /** Cancels the waiting request of the customer, and tells whether there was one. */
    fun cancel(customerId: UUID): Boolean

    /** The last request that the customer sent, whatever became of it. */
    fun findLatest(customerId: UUID): StoredAppointmentRequest?

    /** All the requests that the customer sent, whatever became of them, the last one first. */
    fun findByCustomer(customerId: UUID): List<SentAppointmentRequest>

    /**
     * The request, or null if it is not there. Nobody else can answer or cancel it until the end of the transaction, so
     * that what is read stays true.
     */
    fun lock(id: UUID): OwnedAppointmentRequest?

    /** Closes the request, which must be locked. */
    fun answer(
        id: UUID,
        answer: RequestAnswer,
    )

    /** The appointment made by the last request of the customer that was accepted, unless it is deleted. */
    fun findAcceptedAppointment(customerId: UUID): UUID?

    /** The requests that wait for an answer, the oldest first. */
    fun findWaiting(): List<WaitingAppointmentRequest>

    fun countWaiting(): Int
}
