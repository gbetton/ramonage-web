package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.api.AppointmentRequestsApi
import com.gbetton.ramonage.feature.appointment.toApi
import com.gbetton.ramonage.feature.services.toApi
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.ZoneOffset
import com.gbetton.ramonage.api.model.RequestedSlot as ApiSlot
import com.gbetton.ramonage.api.model.WaitingAppointmentRequest as ApiRequest

/** The appointment requests, for the administrators, checked by RouteAccess. */
@RestController
@RequestMapping("/api")
class AppointmentRequestController(
    private val requests: AppointmentRequests,
) : AppointmentRequestsApi {
    override fun listAppointmentRequests(): ResponseEntity<List<ApiRequest>> =
        ResponseEntity.ok(requests.toAnswer().map { it.toApi() })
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
