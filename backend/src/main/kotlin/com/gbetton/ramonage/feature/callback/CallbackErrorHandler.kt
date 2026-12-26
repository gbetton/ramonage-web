package com.gbetton.ramonage.feature.callback

import com.gbetton.ramonage.feature.customer.InvalidCustomerException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

/** The errors met while creating the customer of a callback request. */
@RestControllerAdvice(assignableTypes = [CallbackController::class])
class CallbackErrorHandler {
    @ExceptionHandler(InvalidCustomerException::class)
    fun invalidCustomer(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()

    @ExceptionHandler(UnknownCallbackRequestException::class)
    fun unknownRequest(): ResponseEntity<Unit> = ResponseEntity.notFound().build()

    @ExceptionHandler(CallbackCustomerExistsException::class)
    fun customerExists(): ResponseEntity<Unit> = ResponseEntity.status(HttpStatus.CONFLICT).build()
}
