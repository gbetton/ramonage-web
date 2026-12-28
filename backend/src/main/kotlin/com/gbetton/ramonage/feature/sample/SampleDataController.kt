package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.api.SampleDataApi
import com.gbetton.ramonage.api.model.SampleData
import com.gbetton.ramonage.api.model.SampleDataFailure
import com.gbetton.ramonage.api.model.SampleDataRequest
import com.gbetton.ramonage.api.model.SampleDataRun
import com.gbetton.ramonage.api.model.SampleDataRunState
import com.gbetton.ramonage.common.EmailAddress
import com.gbetton.ramonage.feature.auth.signedInAdmin
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.instance.InstanceId
import com.gbetton.ramonage.feature.instance.InstanceProperties
import com.gbetton.ramonage.feature.route.RouteSettingsStore
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.ZoneOffset

/** The generation of sample data, on the test instance only: the production instance answers 403. */
@RestController
@RequestMapping("/api")
class SampleDataController(
    private val instance: InstanceProperties,
    private val routeSettings: RouteSettingsStore,
    private val runs: SampleRunStore,
    private val dispatcher: BackgroundDispatcher,
) : SampleDataApi {
    override fun getSampleData(): ResponseEntity<SampleData> {
        if (instance.id != InstanceId.TEST) return ResponseEntity.status(HttpStatus.FORBIDDEN).build()
        return ResponseEntity.ok(
            SampleData(runs = runs.latest(LATEST_RUNS).map { it.toApi() }, departure = departure()),
        )
    }

    override fun generateSampleData(sampleDataRequest: SampleDataRequest): ResponseEntity<SampleDataRun> {
        val request =
            SampleRequest(
                customerCount = sampleDataRequest.customerCount,
                maxKilometers = sampleDataRequest.maxKilometers,
                withAppointments = sampleDataRequest.withAppointments,
                days = sampleDataRequest.days,
                callbackRequests =
                    SampleCallbackCount(
                        toHandle = sampleDataRequest.callbackRequestsToHandle,
                        handled = sampleDataRequest.callbackRequestsHandled,
                    ),
            )
        val status =
            when {
                instance.id != InstanceId.TEST -> HttpStatus.FORBIDDEN
                !request.isValid || !request.hasWork -> HttpStatus.BAD_REQUEST
                departure() == null -> HttpStatus.CONFLICT
                else -> null
            }
        if (status != null) return ResponseEntity.status(status).build()
        // Every request that reaches this controller is signed in, checked by SecurityConfig.
        val run = runs.add(request, EmailAddress.normalize(checkNotNull(signedInAdmin()?.email)))
        dispatcher.dispatch(BackgroundWork.SAMPLE_DATA)
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(run.toApi())
    }

    /** The departure address of the primary administrator, when it is found on the map. */
    private fun departure(): String? =
        routeSettings
            .find(EmailAddress.normalize(instance.defaultAdminEmail))
            ?.takeIf { it.location != null }
            ?.address

    private fun SampleRun.toApi() =
        SampleDataRun(
            customerCount = request.customerCount,
            maxKilometers = request.maxKilometers,
            withAppointments = request.withAppointments,
            days = request.days,
            callbackRequestsToHandle = request.callbackRequests.toHandle,
            callbackRequestsHandled = request.callbackRequests.handled,
            id = id,
            requestedAt = requestedAt.atOffset(ZoneOffset.UTC),
            requestedBy = requestedBy,
            state =
                when (state) {
                    SampleRunState.PENDING -> SampleDataRunState.PENDING
                    SampleRunState.RUNNING -> SampleDataRunState.RUNNING
                    SampleRunState.DONE -> SampleDataRunState.DONE
                    SampleRunState.FAILED -> SampleDataRunState.FAILED
                },
            customersAdded = added.customers,
            appointmentsAdded = added.appointments,
            callbackRequestsAdded = added.callbackRequests,
            failure =
                when (failure) {
                    null -> null
                    SampleRunFailure.NO_DEPARTURE -> SampleDataFailure.NO_DEPARTURE
                    SampleRunFailure.ADDRESSES_NOT_FOUND -> SampleDataFailure.ADDRESSES_NOT_FOUND
                    SampleRunFailure.ADDRESS_SERVICE -> SampleDataFailure.ADDRESS_SERVICE
                    SampleRunFailure.INTERRUPTED -> SampleDataFailure.INTERRUPTED
                },
        )

    private companion object {
        const val LATEST_RUNS = 10
    }
}
