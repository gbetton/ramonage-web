package com.gbetton.ramonage.feature.appointment

import com.gbetton.ramonage.api.TravelsApi
import com.gbetton.ramonage.api.model.TravelToNext
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.OffsetDateTime
import kotlin.math.roundToInt

@RestController
@RequestMapping("/api")
class TravelController(
    private val travels: TravelsToNext,
) : TravelsApi {
    override fun listTravelsToNext(
        from: OffsetDateTime,
        to: OffsetDateTime,
    ): ResponseEntity<List<TravelToNext>> =
        ResponseEntity.ok(
            travels.between(from.toInstant(), to.toInstant()).map { (appointmentId, route) ->
                TravelToNext(appointmentId, route.meters.roundToInt(), route.seconds.roundToInt())
            },
        )

    @ExceptionHandler(InvalidAppointmentException::class)
    fun invalid(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()
}
