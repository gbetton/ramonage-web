package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.api.CustomerVisitsApi
import com.gbetton.ramonage.api.model.SpaceAppointment
import com.gbetton.ramonage.feature.auth.signedInCustomer
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** The visits that the signed-in customer has had: see [CustomerSpaceController]. */
@RestController
@RequestMapping("/api")
class SpaceVisitController(
    private val space: SpaceCustomers,
) : CustomerVisitsApi {
    // Every request that reaches this controller is signed in, checked by RouteAccess.
    override fun listSpacePastAppointments(): ResponseEntity<List<SpaceAppointment>> =
        ResponseEntity.ok(space.pastAppointmentsOf(checkNotNull(signedInCustomer()).customerId))
}
