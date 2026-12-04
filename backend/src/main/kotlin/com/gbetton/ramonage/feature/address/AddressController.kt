package com.gbetton.ramonage.feature.address

import com.gbetton.ramonage.api.AddressesApi
import com.gbetton.ramonage.api.model.AddressSuggestion
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.client.RestClientResponseException

@RestController
@RequestMapping("/api")
class AddressController(
    private val addresses: AddressSearch,
) : AddressesApi {
    override fun suggestAddresses(q: String): ResponseEntity<List<AddressSuggestion>> =
        ResponseEntity.ok(
            addresses.suggest(q).map {
                AddressSuggestion(label = it.label, street = it.street, postcode = it.postcode, city = it.city)
            },
        )

    @ExceptionHandler(AddressServiceException::class)
    fun unavailable(error: AddressServiceException): ResponseEntity<Unit> {
        // Only the kind of failure: its message holds the URL, and so the address typed for a customer.
        val reason =
            (error.cause as? RestClientResponseException)?.statusCode?.toString() ?: error.cause?.javaClass?.simpleName
        log.warn("No address suggestions: {}", reason)
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build()
    }

    private companion object {
        val log = LoggerFactory.getLogger(AddressController::class.java)
    }
}
