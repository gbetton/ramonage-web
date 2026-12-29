package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerInput
import com.gbetton.ramonage.feature.location.Coordinates
import org.springframework.stereotype.Component
import kotlin.random.Random

/**
 * Adds the customers of a generation, as if typed, so that they reach Google Contacts and the history like any other:
 * at real addresses around the departure, none at the address of a customer already there.
 */
@Component
class SampleNewCustomers(
    private val addresses: SampleAddresses,
    private val targets: SampleTargets,
    private val customers: CustomerBook,
    private val runs: SampleRunStore,
) {
    /** Adds the customers of [run], or returns null when too few addresses are found. */
    fun add(
        run: SampleRun,
        departure: Coordinates,
        random: Random,
    ): List<SampleTarget>? {
        val area = SampleArea(run.request.customerCount, run.request.maxKilometers.toDouble())
        val found = addresses.find(departure, area, random, targets.addresses()) ?: return null
        // After the identities of the local sample data and of the earlier generations, even of customers deleted
        // since: the count of customers would go down with them, and give their names and phones again.
        val firstIndex = SampleArea.LOCAL.customerCount + runs.customersAdded()
        return SamplePeople.customers(found, firstIndex).map { sample ->
            val stored = customers.create(sample.input(), Author.Admin(run.requestedBy))
            runs.added(run.id, SampleAdded(customers = 1))
            SampleTarget(stored.id, sample.address.coordinates, sample.address.group)
        }
    }

    private fun SampleCustomer.input() =
        CustomerInput(
            firstName = firstName,
            lastName = lastName,
            phone = phone,
            email = email,
            address = address.label,
            notes = notes,
            inserts = inserts,
            fluePipe = fluePipe,
            heatingSystems = heatingSystems,
        )
}
