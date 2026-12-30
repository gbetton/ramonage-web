package com.gbetton.ramonage.feature.waiting

import com.gbetton.ramonage.api.WaitingApi
import com.gbetton.ramonage.api.model.WaitingCounts
import com.gbetton.ramonage.feature.appointmentrequest.AppointmentRequestStore
import com.gbetton.ramonage.feature.callback.CallbackRequestStore
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** How many requests wait, for the administrators, checked by RouteAccess: asked with every page of the app. */
@RestController
@RequestMapping("/api")
class WaitingCountController(
    private val callbackRequests: CallbackRequestStore,
    private val appointmentRequests: AppointmentRequestStore,
) : WaitingApi {
    override fun getWaitingCounts(): ResponseEntity<WaitingCounts> =
        ResponseEntity.ok(
            WaitingCounts(
                callbackRequests = callbackRequests.countToHandle(),
                appointmentRequests = appointmentRequests.countWaiting(),
            ),
        )
}
