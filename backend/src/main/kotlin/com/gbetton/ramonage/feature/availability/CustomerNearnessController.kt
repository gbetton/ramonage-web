package com.gbetton.ramonage.feature.availability

import com.gbetton.ramonage.api.CustomerNearnessApi
import com.gbetton.ramonage.feature.auth.signedInAdmin
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import com.gbetton.ramonage.api.model.CustomerNearness as ApiCustomerNearness

@RestController
@RequestMapping("/api")
class CustomerNearnessController(
    private val settings: CustomerNearnessSettings,
) : CustomerNearnessApi {
    override fun getCustomerNearness(): ResponseEntity<ApiCustomerNearness> = ResponseEntity.ok(settings.get().toApi())

    override fun changeCustomerNearness(customerNearness: ApiCustomerNearness): ResponseEntity<ApiCustomerNearness> {
        val nearness =
            CustomerNearness(NearnessTravel.valueOf(customerNearness.travel.name), customerNearness.maximum)
        // Every request that reaches this controller is signed in, checked by SecurityConfig.
        return ResponseEntity.ok(settings.change(nearness, by = checkNotNull(signedInAdmin()?.email)).toApi())
    }

    @ExceptionHandler(InvalidCustomerNearnessException::class)
    fun invalid(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()
}

private fun CustomerNearness.toApi() =
    ApiCustomerNearness(travel = ApiCustomerNearness.Travel.valueOf(travel.name), maximum = maximum)
