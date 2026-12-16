package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.address.AddressServiceException
import com.gbetton.ramonage.feature.instance.InstanceId
import com.gbetton.ramonage.feature.instance.InstanceProperties
import com.gbetton.ramonage.feature.location.Coordinates
import com.gbetton.ramonage.feature.location.Geocoder
import com.gbetton.ramonage.feature.workinghours.WorkingHoursStore
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.annotation.Condition
import org.springframework.context.annotation.ConditionContext
import org.springframework.context.annotation.Conditional
import org.springframework.context.event.EventListener
import org.springframework.core.type.AnnotatedTypeMetadata
import org.springframework.stereotype.Component
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/**
 * Fills the database of a local test instance with sample data at start, once its departure address is set in the
 * local settings: 100 fictitious customers at real addresses within 60 km of it (see [SampleGeography] and
 * [SamplePeople]), and their appointments (see [SampleSchedule]). They are added once: at the next starts, nothing
 * happens while they are all there, and they are added again if some were deleted. Refuses to start with the
 * production instance.
 */
@Component
// Only with a departure address, set in config/application-local.yaml: never in the tests nor in a deployment.
@Conditional(DepartureAddressSet::class)
class SampleDataSeeder(
    private val properties: SampleDataProperties,
    private val instance: InstanceProperties,
    private val geocoder: Geocoder,
    private val addresses: SampleAddresses,
    private val store: SampleDataStore,
    private val workingHours: WorkingHoursStore,
) {
    /** The day the appointments are around. */
    internal var today: () -> LocalDate = { LocalDate.now(FRANCE) }

    init {
        check(instance.id == InstanceId.TEST) {
            "Sample data is only for a local test instance: remove SAMPLE_DATA_DEPARTURE_ADDRESS from the settings " +
                "of the ${instance.id.value} instance."
        }
    }

    /** In the background: the app serves requests while the addresses are found. */
    @EventListener(ApplicationReadyEvent::class)
    fun onStart() {
        Thread.ofVirtual().name("sample-data").start { seedAndLog() }
    }

    private fun seedAndLog() {
        try {
            when (val outcome = seed()) {
                is Outcome.Added -> {
                    log.info(
                        "Sample data added: {} customers, {} appointments",
                        outcome.customers,
                        outcome.appointments,
                    )
                }

                Outcome.AlreadyThere -> {
                    log.info("Sample data already there")
                }

                Outcome.DepartureNotFound -> {
                    log.error(
                        "Sample data not added: SAMPLE_DATA_DEPARTURE_ADDRESS, in config/application-local.yaml, " +
                            "is not an address the geocoding service finds",
                    )
                }

                Outcome.AddressesNotFound -> {
                    log.error("Sample data not added: not enough addresses found within 60 km of the departure")
                }
            }
        } catch (error: AddressServiceException) {
            // Only the kind of failure: the message of the cause holds the URL, and so the departure.
            log.error(
                "Sample data not added: the geocoding service did not answer ({})",
                error.cause?.javaClass?.simpleName,
            )
        } catch (
            // Anything else, such as the database being down: logged, and the app goes on without sample data.
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            log.error("Sample data not added", error)
        }
    }

    /** Adds the sample data, unless it is all there; throws [AddressServiceException] when the service fails. */
    internal fun seed(): Outcome {
        if (store.count() == SampleArea.LOCAL.customerCount) return Outcome.AlreadyThere
        val departure = geocoder.locate(properties.departureAddress)
        return if (departure == null) Outcome.DepartureNotFound else seedAround(departure)
    }

    private fun seedAround(departure: Coordinates): Outcome {
        val random = Random(RANDOM_SEED)
        val found = addresses.find(departure, SampleArea.LOCAL, random)
        return if (found == null) Outcome.AddressesNotFound else add(found, random)
    }

    private fun add(
        addresses: List<FoundAddress>,
        random: Random,
    ): Outcome.Added {
        // Some are missing: all are added again, rather than mixed with a plan made another day.
        val customers = SamplePeople.customers(addresses)
        val day = today()
        val taken =
            store.takenBetween(
                day.minusDays(TAKEN_DAYS_BEFORE).atStartOfDay(FRANCE).toInstant(),
                day.plusDays(TAKEN_DAYS_AFTER).atStartOfDay(FRANCE).toInstant(),
            )
        val appointments =
            SampleSchedule.appointments(customers, ScheduleFrame(day, workingHours.find(), FRANCE, taken), random)
        store.replace(customers, appointments, by = instance.defaultAdminEmail)
        return Outcome.Added(customers.size, appointments.size)
    }

    /** What became of the sample data at start. */
    sealed interface Outcome {
        data class Added(
            val customers: Int,
            val appointments: Int,
        ) : Outcome

        data object AlreadyThere : Outcome

        data object DepartureNotFound : Outcome

        data object AddressesNotFound : Outcome
    }

    private companion object {
        // The same plan at each start, given the same addresses.
        const val RANDOM_SEED = 31_415

        const val TAKEN_DAYS_BEFORE = 400L
        const val TAKEN_DAYS_AFTER = 60L
        val FRANCE: ZoneId = ZoneId.of("Europe/Paris")
        val log = LoggerFactory.getLogger(SampleDataSeeder::class.java)
    }
}

/** Whether a departure address is set for the sample data: not blank, whatever it holds, such as an apostrophe. */
class DepartureAddressSet : Condition {
    override fun matches(
        context: ConditionContext,
        metadata: AnnotatedTypeMetadata,
    ) = !context.environment.getProperty("ramonage.sample-data.departure-address").isNullOrBlank()
}
