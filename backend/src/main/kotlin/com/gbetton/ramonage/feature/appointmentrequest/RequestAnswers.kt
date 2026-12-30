package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.feature.appointment.AppointmentBook
import com.gbetton.ramonage.feature.appointment.AppointmentInput
import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.email.EmailQueue
import com.gbetton.ramonage.feature.services.ServiceDurationSettings
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.util.UUID

/** What the administrators answer to the appointment requests: a request is answered once. */
@Component
class RequestAnswers(
    private val store: AppointmentRequestStore,
    private val appointments: AppointmentBook,
    private val durations: ServiceDurationSettings,
    private val emails: EmailQueue,
) {
    // Replaced by the tests, to fix the time.
    internal var clock: Clock = Clock.systemUTC()

    /**
     * Makes the appointment that the customer asked for at [startsAt], with their message as notes, and closes the
     * request, on behalf of the signed-in administrator [by]. An email then tells the customer, in the background: the
     * appointment stays even if it cannot be sent. When the slot is not free any more, nothing changes.
     */
    @Transactional
    fun accept(
        id: UUID,
        startsAt: Instant,
        by: String,
    ): StoredAppointment {
        val (customerId, stored) = lockWaiting(id)
        val (services, slots, message) = stored.request
        if (startsAt !in slots) throw SlotNotAskedException()
        if (!startsAt.isAfter(clock.instant())) throw SlotStartedException()
        val input = AppointmentInput(customerId, startsAt, durations.get().of(services), message, services)
        val appointment = appointments.create(input, by)
        store.answer(id, RequestAnswer(RequestState.ACCEPTED, by, appointment.id))
        emails.add(RequestAcceptedEmail.KIND, customerId)
        return appointment
    }

    /**
     * Closes the request without an appointment, on behalf of the signed-in administrator [by]. An email then invites
     * the customer to choose other slots, in the background.
     */
    @Transactional
    fun refuse(
        id: UUID,
        by: String,
    ) {
        val (customerId) = lockWaiting(id)
        store.answer(id, RequestAnswer(RequestState.REFUSED, by))
        emails.add(RequestRefusedEmail.KIND, customerId)
    }

    private fun lockWaiting(id: UUID): OwnedAppointmentRequest {
        val request = store.lock(id) ?: throw UnknownRequestException(id)
        if (request.stored.state != RequestState.WAITING) throw RequestNotWaitingException()
        return request
    }
}

class UnknownRequestException(
    id: UUID,
) : RuntimeException("There is no appointment request $id")

class RequestNotWaitingException : RuntimeException("The request was answered or cancelled")

class SlotNotAskedException : RuntimeException("The slot is not one of the request")

class SlotStartedException : RuntimeException("The slot has already started")
