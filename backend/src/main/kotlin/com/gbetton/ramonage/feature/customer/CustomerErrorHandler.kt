package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.api.model.CustomerConflict
import com.gbetton.ramonage.api.model.CustomerName
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

/** The errors of the customer controllers, answered the same way by each of them. */
@RestControllerAdvice(assignableTypes = [CustomerController::class, CustomerPageController::class])
class CustomerErrorHandler {
    @ExceptionHandler(InvalidCustomerException::class)
    fun invalid(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()

    @ExceptionHandler(UnknownCustomerException::class)
    fun notFound(): ResponseEntity<Unit> = ResponseEntity.notFound().build()

    @ExceptionHandler(CustomerPhoneUsedException::class)
    fun phoneUsed(exception: CustomerPhoneUsedException): ResponseEntity<CustomerConflict> = conflict(exception)

    @ExceptionHandler(CustomerEmailUsedException::class)
    fun emailUsed(): ResponseEntity<CustomerConflict> = conflict(CustomerConflict.Code.EMAIL_USED)

    @ExceptionHandler(CustomerAppointmentPlannedException::class)
    fun appointmentPlanned(): ResponseEntity<CustomerConflict> = conflict(CustomerConflict.Code.APPOINTMENT_PLANNED)
}

/** The answer when a customer cannot be saved because of what is already stored. */
internal fun conflict(
    code: CustomerConflict.Code,
    customer: CustomerName? = null,
): ResponseEntity<CustomerConflict> = ResponseEntity.status(HttpStatus.CONFLICT).body(CustomerConflict(code, customer))

/** The answer when the phone number is another customer's, for the administrators only: it tells whose. */
internal fun conflict(exception: CustomerPhoneUsedException): ResponseEntity<CustomerConflict> =
    conflict(
        CustomerConflict.Code.PHONE_USED,
        exception.holder.let {
            CustomerName(
                id = it.id,
                lastName = it.fields.lastName,
                firstName = it.fields.firstName,
            )
        },
    )
