package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.api.model.CustomerConflict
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

    @ExceptionHandler(CustomerEmailUsedException::class)
    fun emailUsed(): ResponseEntity<CustomerConflict> = conflict(CustomerConflict.Code.EMAIL_USED)
}

/** The answer when a customer cannot be saved because of what is already stored. */
internal fun conflict(code: CustomerConflict.Code): ResponseEntity<CustomerConflict> =
    ResponseEntity.status(HttpStatus.CONFLICT).body(CustomerConflict(code))
