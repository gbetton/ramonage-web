package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.api.CustomerSpaceApi
import com.gbetton.ramonage.api.model.SpaceAddressSuggestion
import com.gbetton.ramonage.api.model.SpaceAppointment
import com.gbetton.ramonage.api.model.SpaceContactDetails
import com.gbetton.ramonage.api.model.SpaceCustomer
import com.gbetton.ramonage.api.model.SpaceInstallation
import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.feature.address.AddressSearch
import com.gbetton.ramonage.feature.appointment.AppointmentBook
import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.auth.signedInCustomer
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.InvalidCustomerException
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.gbetton.ramonage.feature.customer.toHeatingSystemTypes
import com.gbetton.ramonage.feature.customer.toHeatingSystems
import com.gbetton.ramonage.feature.customer.toInsertTypes
import com.gbetton.ramonage.feature.customer.toInserts
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.ZoneOffset
import java.util.UUID

/** For the signed-in customer only, checked by RouteAccess, and about them only: see [signedInCustomer]. */
@RestController
@RequestMapping("/api")
class CustomerSpaceController(
    private val customers: CustomerBook,
    private val appointments: AppointmentBook,
    private val addresses: AddressSearch,
) : CustomerSpaceApi {
    override fun getSpaceCustomer(): ResponseEntity<SpaceCustomer> = answer(customers.find(currentId()))

    override fun updateSpaceContactDetails(spaceContactDetails: SpaceContactDetails): ResponseEntity<SpaceCustomer> =
        answer(
            customers.updateContactDetails(
                currentId(),
                phone = spaceContactDetails.phone,
                address = spaceContactDetails.address,
                by = Author.Customer,
            ),
        )

    override fun updateSpaceInstallation(spaceInstallation: SpaceInstallation): ResponseEntity<SpaceCustomer> =
        answer(
            customers.updateInstallation(
                currentId(),
                inserts = spaceInstallation.inserts.toInserts(),
                fluePipe = spaceInstallation.fluePipe,
                heatingSystems = spaceInstallation.heatingSystems.toHeatingSystems(),
                by = Author.Customer,
            ),
        )

    override fun suggestSpaceAddresses(q: String): ResponseEntity<List<SpaceAddressSuggestion>> =
        ResponseEntity.ok(
            addresses.suggest(q).map {
                SpaceAddressSuggestion(label = it.label, street = it.street, postcode = it.postcode, city = it.city)
            },
        )

    @ExceptionHandler(InvalidCustomerException::class)
    fun invalid(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()

    // Every request that reaches this controller is signed in, checked by RouteAccess.
    private fun currentId(): UUID = checkNotNull(signedInCustomer()).customerId

    private fun answer(stored: StoredCustomer): ResponseEntity<SpaceCustomer> {
        val customer = stored.fields
        val visits = appointments.visitsOf(stored.id)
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
