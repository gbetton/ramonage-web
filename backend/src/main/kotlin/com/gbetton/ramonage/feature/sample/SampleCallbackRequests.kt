package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.callback.CallbackRequest
import com.gbetton.ramonage.feature.callback.CallbackRequestStore
import com.gbetton.ramonage.feature.callback.StoredCallbackRequest
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.services.ServiceKind
import org.springframework.stereotype.Component
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.random.Random

/**
 * Adds the callback requests of a generation, sent over the last weeks by fictitious visitors: some to handle, the
 * others handled, of which some led to a customer of the generation.
 */
@Component
class SampleCallbackRequests(
    private val requests: CallbackRequestStore,
    private val customers: CustomerBook,
    private val targets: SampleTargets,
    private val runs: SampleRunStore,
) {
    /**
     * The requests of [run], sent before [now] from the towns of the customers, or the one of the [departure] address
     * without any. One handled request in [LINKED_EVERY] is the one a customer among those [added] was created from.
     */
    fun add(
        run: SampleRun,
        added: List<SampleTarget>,
        departure: String,
        now: Instant,
        random: Random,
    ) {
        val count = run.request.callbackRequests
        if (count.total == 0) return
        val towns =
            targets
                .addresses()
                .mapNotNull(::townOf)
                .distinct()
                .ifEmpty { listOf(departureTown(departure)) }
        val visitors =
            generateSequence { random.nextInt(FIRST_VISITOR, LAST_VISITOR) }
                .distinct()
                .map { visitor(it, towns.random(random)) }
                .iterator()
        val converted = added.shuffled(random).take(count.handled / LINKED_EVERY)

        repeat(count.toHandle) {
            keep(run, visitors.next(), now.minus(upTo(TO_HANDLE_SINCE, random)))
        }
        repeat(count.handled - converted.size) {
            val sentAt = now.minus(upTo(HANDLED_SINCE, random))
            val handledAt = minOf(now, sentAt.plus(upTo(HANDLED_WITHIN, random)))
            keep(run, visitors.next(), sentAt, handledAt)
        }
        converted.forEach { target ->
            // Handled now, as when an administrator creates the customer from the request.
            val sentAt = now.minus(upTo(HANDLED_WITHIN, random))
            keep(run, requestOf(target.customerId, towns.first()), sentAt, now, target.customerId)
        }
    }

    private fun keep(
        run: SampleRun,
        request: CallbackRequest,
        sentAt: Instant,
        handledAt: Instant? = null,
        customerId: UUID? = null,
    ) {
        requests.insert(StoredCallbackRequest(UUID.randomUUID(), request, sentAt, handledAt, customerId))
        runs.added(run.id, SampleAdded(callbackRequests = 1))
    }

    private fun visitor(
        index: Int,
        town: String,
    ): CallbackRequest {
        val (firstName, lastName, phone) = SamplePeople.identity(index)
        val services = SERVICES[index % SERVICES.size]
        val inserts = if (ServiceKind.CHIMNEY_SWEEPING in services) INSERTS[index % INSERTS.size] else emptySet()
        return CallbackRequest(services, inserts, lastName, firstName, phone, town)
    }

    /** The request the customer [id] was created from; from [otherTown] when their address tells none. */
    private fun requestOf(
        id: UUID,
        otherTown: String,
    ): CallbackRequest {
        val customer = customers.find(id).fields
        return CallbackRequest(
            services = setOf(ServiceKind.CHIMNEY_SWEEPING),
            inserts = customer.inserts,
            lastName = customer.lastName,
            firstName = checkNotNull(customer.firstName) { "A sample customer has a first name" },
            phone = customer.phone,
            town = townOf(customer.address) ?: otherTown,
        )
    }

    internal companion object {
        /** One handled request in this many has a customer. */
        const val LINKED_EVERY = 3

        // Far after the sample customers, and those the next generations add: a visitor has the phone of none of them,
        // as long as fewer than 5,000 were generated.
        private const val FIRST_VISITOR = 5_000
        private const val LAST_VISITOR = 10_000

        private const val MAX_TOWN_LENGTH = 100

        // Well within the period the requests are kept for: none is deleted soon after it was generated.
        private val TO_HANDLE_SINCE = Duration.ofDays(14)
        private val HANDLED_SINCE = Duration.ofDays(60)
        private val HANDLED_WITHIN = Duration.ofDays(3)

        private val SERVICES =
            listOf(
                setOf(ServiceKind.CHIMNEY_SWEEPING),
                setOf(ServiceKind.CHIMNEY_SWEEPING, ServiceKind.ROOF_CLEANING),
                setOf(ServiceKind.CHIMNEY_SWEEPING),
                setOf(ServiceKind.ROOF_CLEANING),
            )

        // Visitors may give none. Five sets for four sets of services: each goes with every other in turn.
        private val INSERTS =
            listOf(
                setOf(Insert.WOOD),
                emptySet(),
                setOf(Insert.GAS),
                setOf(Insert.OIL),
                setOf(Insert.WOOD, Insert.OIL),
            )

        private val TOWN = Regex("""\b\d{5}\s+([^\d,]+)""")

        /** The town of an address such as "20 Rue de la Paix 74000 Annecy", after its postal code; null without one. */
        fun townOf(address: String): String? =
            TOWN
                .find(address)
                ?.groupValues
                ?.get(1)
                ?.trim()
                ?.takeIf { it.isNotEmpty() && it.length <= MAX_TOWN_LENGTH }

        /** The departure may be typed without a postal code: it is then given as it is. */
        private fun departureTown(departure: String) = townOf(departure) ?: departure.take(MAX_TOWN_LENGTH)

        /** From a minute to [longest]. */
        private fun upTo(
            longest: Duration,
            random: Random,
        ): Duration = Duration.ofMinutes(random.nextLong(1, longest.toMinutes() + 1))
    }
}
