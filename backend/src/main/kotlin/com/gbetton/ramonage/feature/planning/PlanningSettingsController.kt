package com.gbetton.ramonage.feature.planning

import com.gbetton.ramonage.api.PlanningApi
import com.gbetton.ramonage.feature.auth.signedInAdmin
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import com.gbetton.ramonage.api.model.PlanningSettings as ApiPlanningSettings

@RestController
@RequestMapping("/api")
class PlanningSettingsController(
    private val store: PlanningSettingsStore,
) : PlanningApi {
    override fun getPlanningSettings(): ResponseEntity<ApiPlanningSettings> = ResponseEntity.ok(store.find().toApi())

    override fun changePlanningSettings(planningSettings: ApiPlanningSettings): ResponseEntity<ApiPlanningSettings> {
        val settings = PlanningSettings(Travel.valueOf(planningSettings.travel.name))
        // Every request that reaches this controller is signed in, checked by SecurityConfig.
        store.save(settings, by = checkNotNull(signedInAdmin()?.email))
        return ResponseEntity.ok(store.find().toApi())
    }
}

private fun PlanningSettings.toApi() = ApiPlanningSettings(travel = ApiPlanningSettings.Travel.valueOf(travel.name))
