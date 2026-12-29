package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.common.FrenchPhone
import com.gbetton.ramonage.feature.absence.InMemoryAbsenceStore
import com.gbetton.ramonage.feature.address.AddressServiceException
import com.gbetton.ramonage.feature.appointment.AppointmentBook
import com.gbetton.ramonage.feature.appointment.AppointmentConflictException
import com.gbetton.ramonage.feature.appointment.AppointmentInput
import com.gbetton.ramonage.feature.callback.CallbackRequestStore
import com.gbetton.ramonage.feature.callback.StoredCallbackRequest
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerInput
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.gbetton.ramonage.feature.customer.validated
import com.gbetton.ramonage.feature.instance.InstanceId
import com.gbetton.ramonage.feature.instance.InstanceProperties
import com.gbetton.ramonage.feature.location.Coordinates
import com.gbetton.ramonage.feature.route.Departure
import com.gbetton.ramonage.feature.route.InMemoryRouteSettingsStore
import com.gbetton.ramonage.feature.services.ServiceKind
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
import java.time.Duration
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
    private val callbackRequests = mockk<CallbackRequestStore>()
    private val createdCustomers = mutableListOf<CustomerInput>()
    private val createdAppointments = mutableListOf<AppointmentInput>()
    private val stored = mutableListOf<StoredCustomer>()
    private val sent = mutableListOf<StoredCallbackRequest>()

    // Wednesday 16 December 2026, in the morning.
    private val now = Instant.parse("2026-12-16T09:00:00Z")

    init {
        every { targets.addresses() } returns setOf("1 Rue Prise 74000 Ville")
        every { targets.takenBetween(any(), any()) } returns emptyList()
        every { customers.create(any(), any()) } answers {
            createdCustomers += firstArg<CustomerInput>()
            StoredCustomer(UUID.randomUUID(), firstArg<CustomerInput>().validated(), now, now)
                .also { stored += it }
        }
        every { customers.find(any()) } answers { stored.single { it.id == firstArg() } }
        every { callbackRequests.insert(any<StoredCallbackRequest>()) } answers
            { sent += firstArg<StoredCallbackRequest>() }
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
            SampleNewCustomers(addresses, targets, customers, runs),
            SampleAppointments(appointments, InMemoryWorkingHoursStore(), InMemoryAbsenceStore(), targets, runs),
            SampleCallbackRequests(callbackRequests, customers, targets, runs),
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
        assertEquals(20, done.added.customers)
        assertEquals(20, done.added.appointments)
        assertEquals(20, createdCustomers.map { it.lastName to it.firstName }.distinct().size)
        verify(exactly = 20) { customers.create(any(), Author.Admin("secretariat@example.com")) }
        verify(exactly = 20) { appointments.create(any(), "secretariat@example.com") }
        assertTrue(createdAppointments.all { it.startsAt > Instant.parse("2026-12-16T23:00:00Z") })
        assertTrue(createdAppointments.all { it.startsAt < Instant.parse("2026-12-30T23:00:00Z") })
    }

    @Test
    fun `adds callback requests, to handle and handled, some of these leading to a new customer`() {
        withDeparture()
        every { addresses.find(any(), any(), any(), any()) } returns foundAddresses(8)
        val request =
            SampleRequest(8, 30, withAppointments = false, days = 14, SampleCallbackCount(toHandle = 5, handled = 10))
        val run = runs.add(request, "admin@example.com")

        generator().run()

        assertEquals(SampleAdded(customers = 8, callbackRequests = 15), runs.find(run.id).added)
        val (handled, toHandle) = sent.partition { it.handledAt != null }
        assertEquals(5, toHandle.size)
        assertEquals(10, handled.size)
        assertTrue(sent.all { it.sentAt < now && it.sentAt > now.minus(Duration.ofDays(61)) })
        assertTrue(handled.all { it.sentAt < it.handledAt && checkNotNull(it.handledAt) <= now })
        assertEquals(15, sent.distinctBy { it.request.phone }.size)
        assertEquals(setOf("Ville"), sent.map { it.request.town }.toSet())
        val linked = sent.filter { it.customerId != null }
        assertEquals(3, linked.size)
        assertTrue(linked.all { it.handledAt == now })
        linked.forEach { link ->
            val visitor = link.request
            val customer = stored.single { it.id == link.customerId }.fields
            assertEquals(
                listOf(customer.lastName, customer.firstName, customer.phone),
                listOf(visitor.lastName, visitor.firstName, visitor.phone),
            )
        }
    }

    @Test
    fun `adds callback requests alone, linked to no customer already there, from the town of the departure`() {
        withDeparture()
        every { targets.addresses() } returns setOf("Lieu-dit sans code postal")
        val request =
            SampleRequest(0, 30, withAppointments = false, days = 14, SampleCallbackCount(toHandle = 50, handled = 50))
        val run = runs.add(request, "admin@example.com")

        generator().run()

        assertEquals(SampleAdded(callbackRequests = 100), runs.find(run.id).added)
        assertTrue(sent.all { it.customerId == null && it.request.town == "Annecy" })
        // As the form and the database want them.
        assertTrue(sent.all { FrenchPhone.isValid(it.request.phone) && it.request.services.isNotEmpty() })
        assertTrue(
            sent.all { it.request.inserts.isEmpty() || ServiceKind.CHIMNEY_SWEEPING in it.request.services },
        )
        assertEquals(3, sent.distinctBy { it.request.services }.size)
        verify(exactly = 0) { appointments.create(any(), any()) }
    }

    @Test
    fun `reads the town of an address after its postal code`() {
        assertEquals("Annecy", SampleCallbackRequests.townOf("20 Rue de la Paix 74000 Annecy"))
        assertEquals("La Roche-sur-Foron", SampleCallbackRequests.townOf("1 Rue A, 74800 La Roche-sur-Foron, France"))
        assertNull(SampleCallbackRequests.townOf("Lieu-dit Les Bois"))
    }

    @Test
    fun `names the new customers after those of the earlier generations, even deleted since`() {
        withDeparture()
        every { addresses.find(any(), any(), any(), any()) } returns foundAddresses(1)
        val earlier = runs.add(SampleRequest(3, 10, withAppointments = false, days = 30), "admin@example.com")
        runs.added(earlier.id, SampleAdded(customers = 3))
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

        assertEquals(3, runs.find(run.id).added.customers)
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

        assertEquals(0, runs.find(run.id).added.customers)
        assertEquals(3, runs.find(run.id).added.appointments)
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
        assertEquals(0, runs.find(run.id).added.appointments)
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
