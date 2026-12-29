package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.api.CustomerSpaceApi
import com.gbetton.ramonage.api.model.SpaceCustomer
import com.gbetton.ramonage.feature.auth.signedInCustomer
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.toHeatingSystemTypes
import com.gbetton.ramonage.feature.customer.toInsertTypes
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** For the signed-in customer only, checked by RouteAccess, and about them only: see [signedInCustomer]. */
@RestController
@RequestMapping("/api")
class CustomerSpaceController(
    private val customers: CustomerBook,
) : CustomerSpaceApi {
    override fun getSpaceCustomer(): ResponseEntity<SpaceCustomer> {
        val customer = customers.find(checkNotNull(signedInCustomer()).customerId).fields
        return ResponseEntity.ok(
            SpaceCustomer(
                firstName = customer.firstName,
                lastName = customer.lastName,
                phone = customer.phone,
                address = customer.address,
                inserts = customer.inserts.toInsertTypes(),
                fluePipe = customer.fluePipe,
                heatingSystems = customer.heatingSystems.toHeatingSystemTypes(),
            ),
        )
    }
}
