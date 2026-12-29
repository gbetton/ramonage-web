package com.gbetton.ramonage.feature.services

/** How long each kind of service usually takes, in minutes. */
data class ServiceDurations(
    val chimneySweeping: Int,
    val roofCleaning: Int,
) {
    /** How long an appointment for the [services] lasts, in minutes: their sum. */
    fun of(services: Set<ServiceKind>): Int =
        services.sumOf {
            when (it) {
                ServiceKind.CHIMNEY_SWEEPING -> chimneySweeping
                ServiceKind.ROOF_CLEANING -> roofCleaning
            }
        }
}

/** Where the durations of the services are kept: there are always some, set at the creation of the database. */
interface ServiceDurationStore {
    fun find(): ServiceDurations

    /** Replaces the durations, on behalf of the administrator [by]. */
    fun save(
        durations: ServiceDurations,
        by: String,
    )
}
