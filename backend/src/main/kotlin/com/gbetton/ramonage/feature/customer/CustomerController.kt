package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.api.CustomersApi
import com.gbetton.ramonage.api.model.Customer
import com.gbetton.ramonage.api.model.CustomerDetails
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

    private fun CustomerDetails.toInput() = CustomerInput(firstName, lastName, phone, email, address, notes)

    private fun StoredCustomer.toApi() =
        Customer(
            id = id,
            firstName = fields.firstName,
            lastName = fields.lastName,
            phone = fields.phone,
            email = fields.email,
            address = fields.address,
            notes = fields.notes,
            createdAt = createdAt.atOffset(ZoneOffset.UTC),
            updatedAt = updatedAt.atOffset(ZoneOffset.UTC),
        )
}
