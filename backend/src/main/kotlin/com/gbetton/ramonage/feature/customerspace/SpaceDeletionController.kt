package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.api.CustomerDeletionApi
import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.feature.auth.CustomerSessions
import com.gbetton.ramonage.feature.auth.signedInCustomer
import com.gbetton.ramonage.feature.customer.CustomerAppointmentPlannedException
import com.gbetton.ramonage.feature.customer.CustomerBook
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** Deletes the signed-in customer, at their own request: see [CustomerSpaceController]. */
@RestController
@RequestMapping("/api")
class SpaceDeletionController(
    private val customers: CustomerBook,
    private val sessions: CustomerSessions,
) : CustomerDeletionApi {
    override fun deleteSpaceCustomer(): ResponseEntity<Unit> {
        // Every request that reaches this controller is signed in, checked by RouteAccess.
        val id = checkNotNull(signedInCustomer()).customerId
        customers.delete(id, by = Author.Customer)
        // This one included. One opened meanwhile ends at its next request: see RemovedCustomerFilter.
        sessions.close(id)
        return ResponseEntity.noContent().build()
    }

    @ExceptionHandler(CustomerAppointmentPlannedException::class)
    fun appointmentPlanned(): ResponseEntity<Unit> = ResponseEntity.status(HttpStatus.CONFLICT).build()
}
