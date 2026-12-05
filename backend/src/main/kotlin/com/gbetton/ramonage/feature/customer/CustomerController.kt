package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.api.CustomersApi
import com.gbetton.ramonage.api.model.Customer
import com.gbetton.ramonage.api.model.CustomerDetails
import com.gbetton.ramonage.api.model.HeatingSystemType
import com.gbetton.ramonage.api.model.InsertType
import com.gbetton.ramonage.feature.auth.signedInAdmin
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.ZoneOffset
import java.util.UUID

@RestController
@RequestMapping("/api")
class CustomerController(
    private val customers: CustomerBook,
) : CustomersApi {
    override fun listCustomers(): ResponseEntity<List<Customer>> =
        ResponseEntity.ok(customers.list().map { it.toApi() })

    override fun createCustomer(customerDetails: CustomerDetails): ResponseEntity<Customer> =
        ResponseEntity
            .status(HttpStatus.CREATED)
            .body(customers.create(customerDetails.toInput(), by = currentEmail()).toApi())

    override fun updateCustomer(
        id: UUID,
        customerDetails: CustomerDetails,
    ): ResponseEntity<Customer> =
        ResponseEntity.ok(customers.update(id, customerDetails.toInput(), currentEmail()).toApi())

    override fun deleteCustomer(id: UUID): ResponseEntity<Unit> {
        customers.delete(id, currentEmail())
        return ResponseEntity.noContent().build()
    }

    @ExceptionHandler(InvalidCustomerException::class)
    fun invalid(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()

    @ExceptionHandler(UnknownCustomerException::class)
    fun notFound(): ResponseEntity<Unit> = ResponseEntity.notFound().build()

    // Every request that reaches this controller is signed in, checked by SecurityConfig.
    private fun currentEmail(): String = checkNotNull(signedInAdmin()?.email)

    private fun CustomerDetails.toInput() =
        CustomerInput(
            firstName = firstName,
            lastName = lastName,
            phone = phone,
            email = email,
            address = address,
            notes = notes,
            inserts = inserts.mapTo(mutableSetOf()) { Insert.of(it.value) },
            fluePipe = fluePipe,
            heatingSystems = heatingSystems.mapTo(mutableSetOf()) { HeatingSystem.of(it.value) },
        )

    private fun StoredCustomer.toApi() =
        Customer(
            id = id,
            firstName = fields.firstName,
            lastName = fields.lastName,
            phone = fields.phone,
            email = fields.email,
            address = fields.address,
            notes = fields.notes,
            // Always in the same order, that of the choices in the form.
            inserts = fields.inserts.sorted().mapTo(linkedSetOf()) { InsertType.forValue(it.value) },
            fluePipe = fields.fluePipe,
            heatingSystems =
                fields.heatingSystems.sorted().mapTo(
                    linkedSetOf(),
                ) { HeatingSystemType.forValue(it.value) },
            createdAt = createdAt.atOffset(ZoneOffset.UTC),
            updatedAt = updatedAt.atOffset(ZoneOffset.UTC),
        )
}
