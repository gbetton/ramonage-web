package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.api.CustomerSpaceApi
import com.gbetton.ramonage.api.model.SpaceAddressSuggestion
import com.gbetton.ramonage.api.model.SpaceContactDetails
import com.gbetton.ramonage.api.model.SpaceContactDetailsConflict
import com.gbetton.ramonage.api.model.SpaceCustomer
import com.gbetton.ramonage.api.model.SpaceInstallation
import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.feature.address.AddressSearch
import com.gbetton.ramonage.feature.auth.signedInCustomer
import com.gbetton.ramonage.feature.customer.CustomerAppointmentPlannedException
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerPhoneUsedException
import com.gbetton.ramonage.feature.customer.InvalidCustomerException
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.gbetton.ramonage.feature.customer.toHeatingSystems
import com.gbetton.ramonage.feature.customer.toInserts
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** For the signed-in customer only, checked by RouteAccess, and about them only: see [signedInCustomer]. */
@RestController
@RequestMapping("/api")
class CustomerSpaceController(
    private val customers: CustomerBook,
    private val addresses: AddressSearch,
    private val space: SpaceCustomers,
    private val phoneChanges: PhoneChangeLimit,
) : CustomerSpaceApi {
    override fun getSpaceCustomer(): ResponseEntity<SpaceCustomer> = answer(customers.find(currentId()))

    override fun updateSpaceContactDetails(spaceContactDetails: SpaceContactDetails): ResponseEntity<SpaceCustomer> {
        val id = currentId()
        val changesPhone = spaceContactDetails.phone.trim() != customers.find(id).fields.phone
        if (changesPhone && !phoneChanges.allow(id)) {
            log.warn("Refused a change of phone number: too many attempts")
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build()
        }
        return answer(
            customers.updateContactDetails(
                id,
                phone = spaceContactDetails.phone,
                address = spaceContactDetails.address,
                by = Author.Customer,
            ),
        )
    }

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

    // Without whose it is: it is another customer's record.
    @ExceptionHandler(CustomerPhoneUsedException::class)
    fun phoneUsed(): ResponseEntity<SpaceContactDetailsConflict> = conflict(SpaceContactDetailsConflict.Code.PHONE_USED)

    @ExceptionHandler(CustomerAppointmentPlannedException::class)
    fun appointmentPlanned(): ResponseEntity<SpaceContactDetailsConflict> =
        conflict(SpaceContactDetailsConflict.Code.APPOINTMENT_PLANNED)

    private fun conflict(code: SpaceContactDetailsConflict.Code) =
        ResponseEntity.status(HttpStatus.CONFLICT).body(SpaceContactDetailsConflict(code))

    // Every request that reaches this controller is signed in, checked by RouteAccess.
    private fun currentId(): UUID = checkNotNull(signedInCustomer()).customerId

    private fun answer(stored: StoredCustomer): ResponseEntity<SpaceCustomer> = ResponseEntity.ok(space.of(stored))

    private companion object {
        val log = LoggerFactory.getLogger(CustomerSpaceController::class.java)
    }
}
