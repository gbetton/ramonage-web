package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.api.CustomerSpaceApi
import com.gbetton.ramonage.api.model.SpaceAppointment
import com.gbetton.ramonage.api.model.SpaceCustomer
import com.gbetton.ramonage.feature.appointment.AppointmentBook
import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.auth.signedInCustomer
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.toHeatingSystemTypes
import com.gbetton.ramonage.feature.customer.toInsertTypes
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.ZoneOffset

/** For the signed-in customer only, checked by RouteAccess, and about them only: see [signedInCustomer]. */
@RestController
@RequestMapping("/api")
class CustomerSpaceController(
    private val customers: CustomerBook,
    private val appointments: AppointmentBook,
) : CustomerSpaceApi {
    override fun getSpaceCustomer(): ResponseEntity<SpaceCustomer> {
        val customerId = checkNotNull(signedInCustomer()).customerId
        val customer = customers.find(customerId).fields
        val visits = appointments.visitsOf(customerId)
        return ResponseEntity.ok(
            SpaceCustomer(
                firstName = customer.firstName,
                lastName = customer.lastName,
                phone = customer.phone,
                address = customer.address,
                inserts = customer.inserts.toInsertTypes(),
                fluePipe = customer.fluePipe,
                heatingSystems = customer.heatingSystems.toHeatingSystemTypes(),
                nextAppointment = visits.next?.toSpace(),
                lastAppointment = visits.last?.toSpace(),
            ),
        )
    }
}

private fun StoredAppointment.toSpace() = SpaceAppointment(startsAt = fields.startsAt.atOffset(ZoneOffset.UTC))
