package com.gbetton.ramonage.feature.address

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.client.RestClientResponseException

/** The answer of the controllers that suggest addresses or towns, when the service does not answer. */
@RestControllerAdvice
class AddressErrorHandler {
    @ExceptionHandler(AddressServiceException::class)
    fun unavailable(error: AddressServiceException): ResponseEntity<Unit> {
        // Only the kind of failure: its message holds the URL, and so the address or the town typed.
        val reason =
            (error.cause as? RestClientResponseException)?.statusCode?.toString() ?: error.cause?.javaClass?.simpleName
        log.warn("No address suggestions: {}", reason)
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build()
    }

    private companion object {
        val log = LoggerFactory.getLogger(AddressErrorHandler::class.java)
    }
}
