package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.api.CustomersApi
import com.gbetton.ramonage.api.model.Customer
import com.gbetton.ramonage.api.model.CustomerDetails
import com.gbetton.ramonage.api.model.HeatingSystemType
import com.gbetton.ramonage.api.model.InsertType
import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.auth.signedInAdmin
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.ZoneOffset
import java.util.UUID

@RestController
@RequestMapping("/api")
class CustomerController(
    private val customers: CustomerBook,
) : CustomersApi {
    override fun getCustomer(id: UUID): ResponseEntity<Customer> = ResponseEntity.ok(customers.find(id).toApi())

    override fun createCustomer(customerDetails: CustomerDetails): ResponseEntity<Customer> =
        ResponseEntity
            .status(HttpStatus.CREATED)
            .body(customers.create(customerDetails.toInput(), by = currentAdmin()).toApi())

    override fun updateCustomer(
        id: UUID,
        customerDetails: CustomerDetails,
    ): ResponseEntity<Customer> =
        ResponseEntity.ok(customers.update(id, customerDetails.toInput(), currentAdmin()).toApi())

    override fun deleteCustomer(id: UUID): ResponseEntity<Unit> {
        customers.delete(id, currentAdmin())
        return ResponseEntity.noContent().build()
    }

    // Every request that reaches this controller is signed in, checked by SecurityConfig.
    private fun currentAdmin() = Author.Admin(checkNotNull(signedInAdmin()?.email))
}

/** The details of a customer as the API receives them. */
internal fun CustomerDetails.toInput() =
    CustomerInput(
        firstName = firstName,
        lastName = lastName,
        phone = phone,
        email = email,
        address = address,
        notes = notes,
        inserts = inserts.toInserts(),
        fluePipe = fluePipe,
        heatingSystems = heatingSystems.toHeatingSystems(),
    )

/** A customer as the API gives it. */
internal fun StoredCustomer.toApi() =
    Customer(
        id = id,
        firstName = fields.firstName,
        lastName = fields.lastName,
        phone = fields.phone,
        email = fields.email,
        address = fields.address,
        notes = fields.notes,
        inserts = fields.inserts.toInsertTypes(),
        fluePipe = fields.fluePipe,
        heatingSystems = fields.heatingSystems.toHeatingSystemTypes(),
        createdAt = createdAt.atOffset(ZoneOffset.UTC),
        updatedAt = updatedAt.atOffset(ZoneOffset.UTC),
    )

/** The insert types as the API receives them. */
internal fun Set<InsertType>.toInserts() = mapTo(mutableSetOf()) { Insert.of(it.value) }

/** The heating systems as the API receives them. */
internal fun Set<HeatingSystemType>.toHeatingSystems() = mapTo(mutableSetOf()) { HeatingSystem.of(it.value) }

/** The insert types as the API gives them, always in the same order: that of the choices in the form. */
internal fun Set<Insert>.toInsertTypes() = sorted().mapTo(linkedSetOf()) { InsertType.forValue(it.value) }

/** The heating systems as the API gives them, always in the same order: that of the choices in the form. */
internal fun Set<HeatingSystem>.toHeatingSystemTypes() =
    sorted().mapTo(linkedSetOf()) { HeatingSystemType.forValue(it.value) }
