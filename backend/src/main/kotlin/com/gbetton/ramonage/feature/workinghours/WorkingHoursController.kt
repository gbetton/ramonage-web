package com.gbetton.ramonage.feature.workinghours

import com.gbetton.ramonage.api.WorkingHoursApi
import com.gbetton.ramonage.feature.auth.signedInAdmin
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import com.gbetton.ramonage.api.model.WorkPeriod as ApiWorkPeriod
import com.gbetton.ramonage.api.model.WorkingHours as ApiWorkingHours

@RestController
@RequestMapping("/api")
class WorkingHoursController(
    private val settings: WorkingHoursSettings,
) : WorkingHoursApi {
    override fun getWorkingHours(): ResponseEntity<ApiWorkingHours> = ResponseEntity.ok(settings.get().toApi())

    override fun changeWorkingHours(workingHours: ApiWorkingHours): ResponseEntity<ApiWorkingHours> =
        // Every request that reaches this controller is signed in, checked by SecurityConfig.
        ResponseEntity.ok(settings.change(workingHours.toHours(), by = checkNotNull(signedInAdmin()?.email)).toApi())

    @ExceptionHandler(InvalidWorkingHoursException::class)
    fun invalid(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()
}

private fun WorkingHours.toApi() = ApiWorkingHours(morning = morning.toApi(), afternoon = afternoon.toApi())

private fun WorkPeriod.toApi() = ApiWorkPeriod(start = start.toString(), end = end.toString())

private fun ApiWorkingHours.toHours() = WorkingHours(morning = morning.toPeriod(), afternoon = afternoon.toPeriod())

private fun ApiWorkPeriod.toPeriod() =
    WorkPeriod(WorkingHoursSettings.parseTime(start), WorkingHoursSettings.parseTime(end))
