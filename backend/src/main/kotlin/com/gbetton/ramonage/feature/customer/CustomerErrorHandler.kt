package com.gbetton.ramonage.feature.customer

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
}
