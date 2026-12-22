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
        withinMeters: Int?,
        withinSeconds: Int?,
    ): ResponseEntity<List<CustomerDistance>> {
        val limit =
            when {
                withinMeters != null && withinSeconds != null -> return ResponseEntity.badRequest().build()
                withinMeters != null -> RoadLimit.Meters(withinMeters)
                withinSeconds != null -> RoadLimit.Seconds(withinSeconds)
                else -> null
            }
        // The customers far as the crow flies are answered at once: only the roads of the others are measured.
        val far = limit?.let { distances.farAsTheCrowFlies(id, to, it) }.orEmpty()
        val roads = distances.from(id, to.filterNot { it in far }).toMap()
        return ResponseEntity.ok(
            to.map { customerId ->
                if (customerId in far) {
                    CustomerDistance(customerId = customerId, far = true)
                } else {
                    val route = roads[customerId]
                    CustomerDistance(
                        customerId = customerId,
                        meters = route?.meters?.roundToInt(),
                        seconds = route?.seconds?.roundToInt(),
                    )
                }
            },
        )
    }
}
