package com.gbetton.ramonage.feature.services

import org.springframework.stereotype.Component

/** The durations of the services are not valid. */
class InvalidServiceDurationsException : RuntimeException("The durations of the services are not valid")

/** Gives and changes how long the services take on the instance. */
@Component
class ServiceDurationSettings(
    private val store: ServiceDurationStore,
) {
    fun get(): ServiceDurations = store.find()

    /** Replaces the durations, on behalf of the signed-in administrator [by], if they are valid. */
    fun change(
        durations: ServiceDurations,
        by: String,
    ): ServiceDurations {
        val valid = listOf(durations.chimneySweeping, durations.roofCleaning).all { it in ALLOWED_MINUTES }
        if (!valid) throw InvalidServiceDurationsException()
        store.save(durations, by)
        return durations
    }

    private companion object {
        // Slots of 30 minutes, like the appointments, up to a day of work.
        @Suppress("MagicNumber")
        val ALLOWED_MINUTES = 30..480 step 30
    }
}
