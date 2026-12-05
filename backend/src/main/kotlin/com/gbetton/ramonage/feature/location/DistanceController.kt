package com.gbetton.ramonage.feature.location

import com.gbetton.ramonage.api.DistancesApi
import com.gbetton.ramonage.api.model.CustomerDistance
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID
import kotlin.math.roundToInt

@RestController
@RequestMapping("/api")
class DistanceController(
    private val distances: Distances,
) : DistancesApi {
    override fun listCustomerDistances(
        to: List<UUID>,
        id: UUID,
    ): ResponseEntity<List<CustomerDistance>> =
        ResponseEntity.ok(
            distances.from(id, to).map { (customerId, route) ->
                CustomerDistance(
                    customerId = customerId,
                    meters = route?.meters?.roundToInt(),
                    seconds = route?.seconds?.roundToInt(),
                )
            },
        )
}
