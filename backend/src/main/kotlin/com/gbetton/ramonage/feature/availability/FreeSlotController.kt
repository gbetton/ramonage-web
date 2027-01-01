package com.gbetton.ramonage.feature.availability

import com.gbetton.ramonage.api.FreeSlotsApi
import com.gbetton.ramonage.api.model.FreeSlotAbsence
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDate
import java.util.UUID
import com.gbetton.ramonage.api.model.FreeDay as ApiFreeDay
import com.gbetton.ramonage.api.model.FreePeriod as ApiFreePeriod
import com.gbetton.ramonage.api.model.FreeSlot as ApiFreeSlot

@RestController
@RequestMapping("/api")
class FreeSlotController(
    private val availability: Availability,
) : FreeSlotsApi {
    override fun listFreeSlots(
        from: LocalDate,
        to: LocalDate,
        durationMinutes: Int,
        except: UUID?,
    ): ResponseEntity<List<ApiFreeDay>> =
        ResponseEntity.ok(availability.between(from, to, durationMinutes, except).map { it.toApi() })

    @ExceptionHandler(InvalidFreeSlotsException::class)
    fun invalid(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()
}

private fun FreeDay.toApi() =
    ApiFreeDay(date = date, worked = worked, morning = morning.toApi(), afternoon = afternoon.toApi())

private fun FreePeriod.toApi() =
    ApiFreePeriod(
        availability = ApiFreePeriod.Availability.forValue(availability.name.lowercase()),
        slots =
            slots.map { slot ->
                ApiFreeSlot(
                    time = slot.time.toString(),
                    besideCustomerIds = slot.beside,
                    suggested = slot.suggested,
                    absence = slot.absence?.let { FreeSlotAbsence(text = it.text) },
                )
            },
    )
