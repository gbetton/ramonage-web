package com.gbetton.ramonage.feature.services

import com.gbetton.ramonage.api.ServiceDurationsApi
import com.gbetton.ramonage.feature.auth.signedInAdmin
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import com.gbetton.ramonage.api.model.ServiceDurations as ApiServiceDurations

@RestController
@RequestMapping("/api")
class ServiceDurationController(
    private val settings: ServiceDurationSettings,
) : ServiceDurationsApi {
    override fun getServiceDurations(): ResponseEntity<ApiServiceDurations> = ResponseEntity.ok(settings.get().toApi())

    override fun changeServiceDurations(serviceDurations: ApiServiceDurations): ResponseEntity<ApiServiceDurations> {
        val durations = ServiceDurations(serviceDurations.chimneySweeping, serviceDurations.roofCleaning)
        // Every request that reaches this controller is signed in, checked by SecurityConfig.
        return ResponseEntity.ok(settings.change(durations, by = checkNotNull(signedInAdmin()?.email)).toApi())
    }

    @ExceptionHandler(InvalidServiceDurationsException::class)
    fun invalid(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()
}

private fun ServiceDurations.toApi() =
    ApiServiceDurations(chimneySweeping = chimneySweeping, roofCleaning = roofCleaning)
