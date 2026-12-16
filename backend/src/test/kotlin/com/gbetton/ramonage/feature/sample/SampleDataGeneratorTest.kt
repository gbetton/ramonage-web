package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.absence.InMemoryAbsenceStore
import com.gbetton.ramonage.feature.address.AddressServiceException
import com.gbetton.ramonage.feature.appointment.AppointmentBook
import com.gbetton.ramonage.feature.appointment.AppointmentConflictException
import com.gbetton.ramonage.feature.appointment.AppointmentInput
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerInput
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.gbetton.ramonage.feature.instance.InstanceId
import com.gbetton.ramonage.feature.instance.InstanceProperties
import com.gbetton.ramonage.feature.location.Coordinates
import com.gbetton.ramonage.feature.route.Departure
import com.gbetton.ramonage.feature.route.InMemoryRouteSettingsStore
import com.gbetton.ramonage.feature.workinghours.InMemoryWorkingHoursStore
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import kotlin.random.Random

class SampleDataGeneratorTest {
    private val runs = InMemorySampleRunStore()
    private val routeSettings = InMemoryRouteSettingsStore()
    private val addresses = mockk<SampleAddresses>()
    private val targets = mockk<SampleTargets>()
    private val customers = mockk<CustomerBook>()
    private val appointments = mockk<AppointmentBook>()
    private val createdCustomers = mutableListOf<CustomerInput>()
    private val createdAppointments = mutableListOf<AppointmentInput>()

    // Wednesday 16 December 2026, in the morning.
    private val now = Instant.parse("2026-12-16T09:00:00Z")

    init {
        every { targets.addresses() } returns setOf("1 Rue Prise 74000 Ville")
        every { targets.takenBetween(any(), any()) } returns emptyList()
        every { customers.create(any(), any()) } answers {
            createdCustomers += firstArg<CustomerInput>()
            StoredCustomer(UUID.randomUUID(), CustomerBook(mockk(), mockk(), mockk()).validate(firstArg()), now, now)
        }
        every { appointments.create(any(), any()) } answers {
            createdAppointments += firstArg<AppointmentInput>()
            mockk()
        }
    }

    private fun generator(instance: InstanceId = InstanceId.TEST) =
        SampleDataGenerator(
            InstanceProperties(instance, "Admin@Example.com"),
            runs,
            routeSettings,
            targets,
            SampleNewCustomers(addresses, targets, customers, runs),
            SampleAppointments(appointments, InMemoryWorkingHoursStore(), InMemoryAbsenceStore(), targets, runs),
        ).apply {
            clock = Clock.fixed(now, ZoneOffset.UTC)
            random = Random(7)
        }

    private fun withDeparture() {
        routeSettings.departures["admin@example.com"] = Departure("20 Rue de la Paix 74000 Annecy", departure)
    }

    private fun foundAddresses(count: Int) =
        List(count) { index ->
            FoundAddress(
                "${index + 2} Rue de l'Exemple 74000 Ville",
                Coordinates(departure.latitude + index / 100.0, departure.longitude),
                SampleGeography.groupOf(index, SampleArea(count, 30.0)),
            )
        }

    @Test
    fun `adds the customers within the distance, as if typed, each with an appointment in the period`() {
        withDeparture()
        every { addresses.find(departure, SampleArea(20, 30.0), any(), setOf("1 Rue Prise 74000 Ville")) } returns
            foundAddresses(20)
        val run = runs.add(SampleRequest(20, 30, withAppointments = true, days = 14), "secretariat@example.com")

        generator().run()

        val done = runs.find(run.id)
        assertEquals(SampleRunState.DONE, done.state)
        assertEquals(20, done.customersAdded)
        assertEquals(20, done.appointmentsAdded)
        assertEquals(20, createdCustomers.map { it.lastName to it.firstName }.distinct().size)
        verify(exactly = 20) { customers.create(any(), "secretariat@example.com") }
        verify(exactly = 20) { appointments.create(any(), "secretariat@example.com") }
        assertTrue(createdAppointments.all { it.startsAt > Instant.parse("2026-12-16T23:00:00Z") })
        assertTrue(createdAppointments.all { it.startsAt < Instant.parse("2026-12-30T23:00:00Z") })
    }

    @Test
    fun `names the new customers after those of the earlier generations, even deleted since`() {
        withDeparture()
        every { addresses.find(any(), any(), any(), any()) } returns foundAddresses(1)
        val earlier = runs.add(SampleRequest(3, 10, withAppointments = false, days = 30), "admin@example.com")
        runs.added(earlier.id, customers = 3, appointments = 0)
        runs.finish(earlier.id, null)
        runs.add(SampleRequest(1, 10, withAppointments = false, days = 30), "admin@example.com")

        generator().run()

        val index = SampleArea.LOCAL.customerCount + 3
        assertEquals(SamplePeople.customers(foundAddresses(index + 1)).last().phone, createdCustomers.single().phone)
    }

    @Test
    fun `adds only the customers when no appointment is asked for`() {
        withDeparture()
        every { addresses.find(any(), any(), any(), any()) } returns foundAddresses(3)
        val run = runs.add(SampleRequest(3, 10, withAppointments = false, days = 30), "admin@example.com")

        generator().run()

        assertEquals(3, runs.find(run.id).customersAdded)
        verify(exactly = 0) { appointments.create(any(), any()) }
    }

    @Test
    fun `gives an appointment to the existing customers without one, nearest first, with no customer to add`() {
        withDeparture()
        val far = SampleTarget(UUID.randomUUID(), Coordinates(46.5, 6.12))
        val near = SampleTarget(UUID.randomUUID(), Coordinates(45.91, 6.12))
        val unknown = SampleTarget(UUID.randomUUID(), null)
        every { targets.withoutUpcoming(now) } returns listOf(far, unknown, near)
        val run = runs.add(SampleRequest(0, 30, withAppointments = true, days = 30), "admin@example.com")

        generator().run()

        assertEquals(0, runs.find(run.id).customersAdded)
        assertEquals(3, runs.find(run.id).appointmentsAdded)
        assertEquals(listOf(near, far, unknown).map { it.customerId }, createdAppointments.map { it.customerId })
        verify(exactly = 0) { customers.create(any(), any()) }
    }

    @Test
    fun `skips an appointment whose slot was taken meanwhile`() {
        withDeparture()
        every { targets.withoutUpcoming(now) } returns listOf(SampleTarget(UUID.randomUUID(), null))
        every { appointments.create(any(), any()) } throws AppointmentConflictException()
        val run = runs.add(SampleRequest(0, 30, withAppointments = true, days = 30), "admin@example.com")

        generator().run()

        assertEquals(SampleRunState.DONE, runs.find(run.id).state)
        assertEquals(0, runs.find(run.id).appointmentsAdded)
    }

    @Test
    fun `fails without a departure located for the primary administrator`() {
        routeSettings.departures["admin@example.com"] = Departure("Lieu-dit inconnu", null)
        val run = runs.add(SampleRequest(5, 30, withAppointments = true, days = 30), "admin@example.com")

        generator().run()

        assertEquals(SampleRunFailure.NO_DEPARTURE, runs.find(run.id).failure)
        verify(exactly = 0) { customers.create(any(), any()) }
    }

    @Test
    fun `fails when too few addresses are found, or the service is out of reach, and runs the next one`() {
        withDeparture()
        every { addresses.find(any(), SampleArea(5, 1.0), any(), any()) } returns null
        every { addresses.find(any(), SampleArea(6, 1.0), any(), any()) } throws AddressServiceException(IOException())
        val notFound = runs.add(SampleRequest(5, 1, withAppointments = false, days = 30), "admin@example.com")
        val unreachable = runs.add(SampleRequest(6, 1, withAppointments = false, days = 30), "admin@example.com")

        generator().run()

        assertEquals(SampleRunFailure.ADDRESSES_NOT_FOUND, runs.find(notFound.id).failure)
        assertEquals(SampleRunFailure.ADDRESS_SERVICE, runs.find(unreachable.id).failure)
        verify(exactly = 0) { customers.create(any(), any()) }
    }

    @Test
    fun `ends as interrupted a generation left running, and does nothing on the production instance`() {
        withDeparture()
        val left = runs.add(SampleRequest(5, 30, withAppointments = false, days = 30), "admin@example.com")
        runs.start()
        val waiting = runs.add(SampleRequest(5, 30, withAppointments = false, days = 30), "admin@example.com")

        generator(InstanceId.PRODUCTION).run()
        assertEquals(SampleRunState.RUNNING, runs.find(left.id).state)
        assertEquals(SampleRunState.PENDING, runs.find(waiting.id).state)

        every { addresses.find(any(), any(), any(), any()) } returns foundAddresses(5)
        generator().run()
        assertEquals(SampleRunFailure.INTERRUPTED, runs.find(left.id).failure)
        assertEquals(SampleRunState.DONE, runs.find(waiting.id).state)
        assertNull(runs.find(waiting.id).failure)
    }

    @Test
    fun `visits a group of neighbors, then a few scattered customers`() {
        val group = List(6) { SampleTarget(UUID.randomUUID(), null, group = 0) }
        val scattered = List(6) { SampleTarget(UUID.randomUUID(), null) }

        val order = SampleDataGenerator.tourOrder(scattered.take(3) + group + scattered.drop(3))

        assertEquals(group + scattered.take(4) + scattered.drop(4), order)
    }
}
