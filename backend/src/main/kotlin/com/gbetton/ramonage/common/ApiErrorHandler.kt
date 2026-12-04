package com.gbetton.ramonage.common

import jakarta.validation.ConstraintViolationException
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

/** Errors shared by every controller of the API. */
@RestControllerAdvice
class ApiErrorHandler {
    /** A parameter breaks a rule of the contract, such as a maximum length: the request is wrong, not the server. */
    @ExceptionHandler(ConstraintViolationException::class)
    fun invalidParameter(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()
}
