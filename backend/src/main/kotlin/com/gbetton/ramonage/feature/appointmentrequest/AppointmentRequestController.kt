package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.api.AppointmentRequestsApi
import com.gbetton.ramonage.api.model.Appointment
import com.gbetton.ramonage.api.model.AppointmentRequestAcceptance
import com.gbetton.ramonage.api.model.AppointmentRequestConflict
import com.gbetton.ramonage.feature.appointment.AppointmentConflictException
import com.gbetton.ramonage.feature.appointment.InvalidAppointmentException
import com.gbetton.ramonage.feature.appointment.toApi
import com.gbetton.ramonage.feature.auth.signedInAdmin
import com.gbetton.ramonage.feature.services.toApi
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.ZoneOffset
import java.util.UUID
import com.gbetton.ramonage.api.model.RequestedSlot as ApiSlot
import com.gbetton.ramonage.api.model.WaitingAppointmentRequest as ApiRequest

/** The appointment requests, for the administrators, checked by RouteAccess. */
@RestController
@RequestMapping("/api")
class AppointmentRequestController(
    private val requests: AppointmentRequests,
    private val answers: RequestAnswers,
) : AppointmentRequestsApi {
    override fun listAppointmentRequests(): ResponseEntity<List<ApiRequest>> =
        ResponseEntity.ok(requests.toAnswer().map { it.toApi() })

    override fun acceptAppointmentRequest(
        id: UUID,
        appointmentRequestAcceptance: AppointmentRequestAcceptance,
    ): ResponseEntity<Appointment> {
        val appointment = answers.accept(id, appointmentRequestAcceptance.startsAt.toInstant(), currentEmail())
        return ResponseEntity.status(HttpStatus.CREATED).body(appointment.toApi())
    }

    override fun refuseAppointmentRequest(id: UUID): ResponseEntity<Unit> {
        answers.refuse(id, currentEmail())
        return ResponseEntity.noContent().build()
    }

    @ExceptionHandler(SlotNotAskedException::class, InvalidAppointmentException::class)
    fun invalid(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()

    @ExceptionHandler(UnknownRequestException::class)
    fun notFound(): ResponseEntity<Unit> = ResponseEntity.notFound().build()

    @ExceptionHandler(SlotStartedException::class, AppointmentConflictException::class)
    fun slotTaken(): ResponseEntity<AppointmentRequestConflict> = conflict(AppointmentRequestConflict.Code.SLOT_TAKEN)

    @ExceptionHandler(RequestNotWaitingException::class)
    fun notWaiting(): ResponseEntity<AppointmentRequestConflict> = conflict(AppointmentRequestConflict.Code.NOT_WAITING)

    private fun conflict(code: AppointmentRequestConflict.Code) =
        ResponseEntity.status(HttpStatus.CONFLICT).body(AppointmentRequestConflict(code))

    // Every request that reaches this controller is signed in, checked by RouteAccess.
    private fun currentEmail(): String = checkNotNull(signedInAdmin()?.email)
}

private fun RequestToAnswer.toApi() =
    ApiRequest(
        id = waiting.id,
        customer = waiting.customer.toApi(),
        services = waiting.request.services.toApi(),
        slots =
            slots.map { (slot, state) ->
                ApiSlot(
                    startsAt = slot.startsAt.atOffset(ZoneOffset.UTC),
                    durationMinutes = durationMinutes,
                    state = ApiSlot.State.forValue(state.name.lowercase()),
                )
            },
        message = waiting.request.message,
        sentAt = waiting.sentAt.atOffset(ZoneOffset.UTC),
    )
