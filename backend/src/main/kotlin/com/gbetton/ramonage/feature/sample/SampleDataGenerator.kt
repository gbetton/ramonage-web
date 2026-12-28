package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.common.EmailAddress
import com.gbetton.ramonage.feature.address.AddressServiceException
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.background.BackgroundWorker
import com.gbetton.ramonage.feature.instance.InstanceId
import com.gbetton.ramonage.feature.instance.InstanceProperties
import com.gbetton.ramonage.feature.route.RouteSettingsStore
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.LocalDate
import kotlin.random.Random

/**
 * Generates the sample customers, appointments and callback requests asked for on the test instance, one generation
 * after the other, in the background. The customers are added as if typed, so that they reach Google Contacts and the
 * history like any other; so are the appointments.
 */
@Component
class SampleDataGenerator(
    private val instance: InstanceProperties,
    private val runs: SampleRunStore,
    private val routeSettings: RouteSettingsStore,
    private val customers: SampleNewCustomers,
    private val appointments: SampleAppointments,
    private val callbackRequests: SampleCallbackRequests,
) : BackgroundWorker {
    override val work = BackgroundWork.SAMPLE_DATA

    // Replaced by the tests, to fix the time and the draw.
    internal var clock: Clock = Clock.systemUTC()
    internal var random: Random = Random.Default

    /** Runs every generation waiting; never on the production instance, whose API refuses them anyway. */
    override fun run() {
        if (instance.id != InstanceId.TEST) return
        // Never two runs at once: a generation still running was stopped with the back end.
        val interrupted = runs.interruptRunning()
        if (interrupted > 0) log.warn("{} sample data generation(s) interrupted", interrupted)
        generateSequence { runs.start() }.forEach { run -> runs.finish(run.id, failureOf(run)) }
    }

    /** Generates the data of [run], and tells why it failed, or null when it did not. */
    private fun failureOf(run: SampleRun): SampleRunFailure? =
        try {
            generate(run)
        } catch (error: AddressServiceException) {
            // Only the kind of failure: the message of the cause holds the URL, and so the departure.
            log.warn(
                "Sample data generation stopped: geocoding service out of reach ({})",
                error.cause?.javaClass?.simpleName,
            )
            SampleRunFailure.ADDRESS_SERVICE
        } catch (
            // Anything else, such as the database being down: the generation fails, and the next ones still run.
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            log.error("Sample data generation stopped", error)
            SampleRunFailure.INTERRUPTED
        }

    private fun generate(run: SampleRun): SampleRunFailure? {
        val settings = routeSettings.find(EmailAddress.normalize(instance.defaultAdminEmail))
        val departure = settings?.location
        val withNewCustomers = run.request.customerCount > 0
        val visited =
            when {
                departure == null -> null
                withNewCustomers -> customers.add(run, departure, random)?.let { tourOrder(it) }
                run.request.withAppointments -> appointments.missing(departure, clock.instant())
                else -> emptyList()
            }
        return when {
            departure == null -> {
                SampleRunFailure.NO_DEPARTURE
            }

            visited == null -> {
                SampleRunFailure.ADDRESSES_NOT_FOUND
            }

            else -> {
                if (run.request.withAppointments) {
                    appointments.add(run, visited, LocalDate.now(clock.withZone(FRANCE)), random)
                }
                // Never linked to a customer already there, who may be a real one.
                val added = if (withNewCustomers) visited else emptyList()
                callbackRequests.add(run, added, settings.address, clock.instant(), random)
                null
            }
        }
    }

    internal companion object {
        private const val SCATTERED_PER_GROUP = 4
        private val log = LoggerFactory.getLogger(SampleDataGenerator::class.java)

        /** The customers in the order of the visits: a group of neighbors, then some scattered ones, and so on. */
        fun tourOrder(added: List<SampleTarget>): List<SampleTarget> {
            val groups = added.filter { it.group != null }.groupBy { it.group }.values
            val scattered = ArrayDeque(added.filter { it.group == null })
            return groups.flatMap { group ->
                group + List(minOf(SCATTERED_PER_GROUP, scattered.size)) { scattered.removeFirst() }
            } + scattered
        }
    }
}
