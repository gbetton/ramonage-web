package com.gbetton.ramonage.feature.appointment

import com.gbetton.ramonage.api.NextAppointmentsApi
import com.gbetton.ramonage.api.model.NextAppointment
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Clock

@RestController
@RequestMapping("/api")
class NextAppointmentController(
    private val nextAppointments: NextAppointments,
) : NextAppointmentsApi {
    // Replaced by the tests, to fix the time.
    internal var clock: Clock = Clock.systemUTC()

    override fun listNextAppointments(): ResponseEntity<List<NextAppointment>> =
        ResponseEntity.ok(
            nextAppointments.from(clock.instant()).map { (customerId, next) ->
                NextAppointment(customerId, next.toApi())
            },
        )
}
