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
    override fun getPlanningSettings(): ResponseEntity<ApiPlanningSettings> =
        ResponseEntity.ok(store.find(signedInEmail()).toApi())

    override fun changePlanningSettings(planningSettings: ApiPlanningSettings): ResponseEntity<ApiPlanningSettings> {
        val email = signedInEmail()
        store.save(email, PlanningSettings(Travel.valueOf(planningSettings.travel.name)))
        return ResponseEntity.ok(store.find(email).toApi())
    }
}

// Every request that reaches this controller is signed in, checked by SecurityConfig. Google addresses are
// case-insensitive: they are kept in lower case.
private fun signedInEmail() = checkNotNull(signedInAdmin()?.email).lowercase()

private fun PlanningSettings.toApi() = ApiPlanningSettings(travel = ApiPlanningSettings.Travel.valueOf(travel.name))
