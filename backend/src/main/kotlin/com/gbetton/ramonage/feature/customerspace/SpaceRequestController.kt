package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.api.CustomerRequestsApi
import com.gbetton.ramonage.api.model.SpaceCustomer
import com.gbetton.ramonage.api.model.SpaceFreeDay
import com.gbetton.ramonage.api.model.SpaceFreeSlots
import com.gbetton.ramonage.api.model.SpaceNewAppointmentRequest
import com.gbetton.ramonage.api.model.SpaceRequestConflict
import com.gbetton.ramonage.feature.appointmentrequest.AppointmentRequest
import com.gbetton.ramonage.feature.appointmentrequest.AppointmentRequests
import com.gbetton.ramonage.feature.appointmentrequest.RequestAlreadyWaitingException
import com.gbetton.ramonage.feature.appointmentrequest.RequestAnsweredException
import com.gbetton.ramonage.feature.appointmentrequest.SlotNotOfferedException
import com.gbetton.ramonage.feature.auth.signedInCustomer
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.services.ServiceKind
import com.gbetton.ramonage.feature.services.UnknownServiceException
import com.gbetton.ramonage.feature.services.toServices
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.YearMonth

/** The appointments that the signed-in customer asks for: see [CustomerSpaceController]. */
@RestController
@RequestMapping("/api")
class SpaceRequestController(
    private val requests: AppointmentRequests,
    private val customers: CustomerBook,
    private val space: SpaceCustomers,
) : CustomerRequestsApi {
    override fun listSpaceFreeSlots(
        services: List<String>,
        month: String?,
    ): ResponseEntity<SpaceFreeSlots> {
        val kinds = services.mapTo(mutableSetOf(), ServiceKind::of)
        val offered = requests.offeredTo(signedInId(), kinds, month?.let(YearMonth::parse))
        return ResponseEntity.ok(
            SpaceFreeSlots(
                firstDay = offered.firstDay,
                lastDay = offered.lastDay,
                days = offered.days.map { day -> SpaceFreeDay(day.date, day.slots.map { it.toSpace() }) },
            ),
        )
    }

    override fun sendSpaceAppointmentRequest(
        spaceNewAppointmentRequest: SpaceNewAppointmentRequest,
    ): ResponseEntity<SpaceCustomer> {
        val customerId = signedInId()
        requests.send(
            customerId,
            AppointmentRequest(
                services = spaceNewAppointmentRequest.services.toServices(),
                slots = spaceNewAppointmentRequest.slots.map { it.toInstant() }.distinct(),
                message = spaceNewAppointmentRequest.message,
            ),
        )
        return ResponseEntity.status(HttpStatus.CREATED).body(space.of(customers.find(customerId)))
    }

    override fun cancelSpaceAppointmentRequest(): ResponseEntity<SpaceCustomer> {
        val customerId = signedInId()
        requests.cancel(customerId)
        return ResponseEntity.ok(space.of(customers.find(customerId)))
    }

    // Every request that reaches this controller is signed in, checked by RouteAccess.
    private fun signedInId() = checkNotNull(signedInCustomer()).customerId

    @ExceptionHandler(UnknownServiceException::class)
    fun invalid(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()

    @ExceptionHandler(SlotNotOfferedException::class)
    fun slotTaken(): ResponseEntity<SpaceRequestConflict> = conflict(SpaceRequestConflict.Code.SLOT_TAKEN)

    @ExceptionHandler(RequestAlreadyWaitingException::class)
    fun alreadyWaiting(): ResponseEntity<SpaceRequestConflict> = conflict(SpaceRequestConflict.Code.REQUEST_WAITING)

    @ExceptionHandler(RequestAnsweredException::class)
    fun alreadyAnswered(): ResponseEntity<SpaceRequestConflict> = conflict(SpaceRequestConflict.Code.REQUEST_ANSWERED)

    private fun conflict(code: SpaceRequestConflict.Code) =
        ResponseEntity.status(HttpStatus.CONFLICT).body(SpaceRequestConflict(code))
}
