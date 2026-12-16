package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.address.AddressServiceException
import com.gbetton.ramonage.feature.instance.InstanceId
import com.gbetton.ramonage.feature.instance.InstanceProperties
import com.gbetton.ramonage.feature.location.Coordinates
import com.gbetton.ramonage.feature.location.Geocoder
import com.gbetton.ramonage.feature.workinghours.InMemoryWorkingHoursStore
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.net.URI
import java.time.Instant
import java.time.LocalDate

class SampleDataSeederTest {
    private val properties =
        SampleDataProperties(
            departureAddress = "1 Place de l'Exemple 74000 Ville",
            reverseUrl = URI("https://reverse.example"),
        )
    private val geocoder = mockk<Geocoder>()
    private val reverse = mockk<ReverseGeocoder>()
    private val store = InMemorySampleDataStore()
    private var found = 0

    private fun seeder(instance: InstanceId = InstanceId.TEST) =
        SampleDataSeeder(
            properties,
            InstanceProperties(instance, "admin@example.com"),
            geocoder,
            SampleAddresses(reverse),
            store,
            InMemoryWorkingHoursStore(),
        ).apply { today = { LocalDate.of(2026, 12, 9) } }

    /** The service finds an address right at each point, each with a number of its own. */
    private fun addressesEverywhere() {
        every { geocoder.locate(properties.departureAddress) } returns departure
        every { reverse.addressNear(any()) } answers
            { "${++found} Rue de l'Exemple 74000 Ville" to firstArg<Coordinates>() }
    }

    @Test
    fun `adds 100 customers within 60 km of the departure, with their appointments, on behalf of the administrator`() {
        addressesEverywhere()

        val outcome = seeder().seed()

        assertEquals(100, store.customers.size)
        assertEquals(SampleDataSeeder.Outcome.Added(100, store.appointments.size), outcome)
        assertTrue(store.appointments.size > 100)
        store.customers.forEach {
            assertTrue(SampleGeography.kilometersBetween(departure, it.address.coordinates) <= 60.0)
        }
        assertEquals("admin@example.com", store.by)
    }

    @Test
    fun `adds nothing while all are there, and adds them all again when some are missing`() {
        addressesEverywhere()
        seeder().seed()

        assertEquals(SampleDataSeeder.Outcome.AlreadyThere, seeder().seed())
        store.customers.removeLast()
        assertEquals(SampleDataSeeder.Outcome.Added(100, store.appointments.size), seeder().seed())
        assertEquals(2, store.replacements)
        assertEquals(100, store.customers.size)
    }

    @Test
    fun `adds nothing when the departure is not found`() {
        every { geocoder.locate(any()) } returns null

        assertEquals(SampleDataSeeder.Outcome.DepartureNotFound, seeder().seed())
        assertTrue(store.customers.isEmpty())
    }

    @Test
    fun `adds nothing when too few addresses are found, such as on the sea`() {
        every { geocoder.locate(any()) } returns departure
        every { reverse.addressNear(any()) } returns null

        assertEquals(SampleDataSeeder.Outcome.AddressesNotFound, seeder().seed())
        verify(exactly = 50) { reverse.addressNear(any()) }
        assertTrue(store.customers.isEmpty())
    }

    @Test
    fun `never takes the same address twice`() {
        every { geocoder.locate(any()) } returns departure
        every { reverse.addressNear(any()) } answers { "1 Rue de l'Exemple 74000 Ville" to firstArg<Coordinates>() }

        assertEquals(SampleDataSeeder.Outcome.AddressesNotFound, seeder().seed())
    }

    @Test
    fun `lets the failures of the geocoding service through`() {
        every { geocoder.locate(any()) } throws AddressServiceException(IllegalStateException("down"))

        assertThrows<AddressServiceException> { seeder().seed() }
    }

    @Test
    fun `runs only with a departure address, whatever it holds`() {
        fun matches(address: String?) =
            DepartureAddressSet().matches(
                mockk { every { environment.getProperty("ramonage.sample-data.departure-address") } returns address },
                mockk(),
            )

        assertTrue(matches("1 Place de l'Exemple 74000 Ville"))
        assertFalse(matches(" "))
        assertFalse(matches(null))
    }

    @Test
    fun `refuses the production instance`() {
        val error = assertThrows<IllegalStateException> { seeder(InstanceId.PRODUCTION) }

        assertTrue(error.message.orEmpty().contains("only for a local test instance"))
    }

    @Test
    fun `leaves the appointments already there free`() {
        addressesEverywhere()
        val taken = TakenTime(Instant.parse("2026-12-10T07:00:00Z"), Instant.parse("2026-12-10T11:00:00Z"))
        store.taken += taken

        seeder().seed()

        assertTrue(
            store.appointments.none {
                it.startsAt < taken.end &&
                    it.startsAt.plusSeconds(it.durationMinutes * 60L) > taken.start
            },
        )
    }
}

/** A [SampleDataStore] in memory, for tests without a database. */
class InMemorySampleDataStore : SampleDataStore {
    val customers = mutableListOf<SampleCustomer>()
    val appointments = mutableListOf<SampleAppointment>()
    val taken = mutableListOf<TakenTime>()
    var replacements = 0
    var by: String? = null

    override fun count() = customers.size

    override fun takenBetween(
        from: Instant,
        to: Instant,
    ) = taken.filter { it.start < to && it.end > from }

    override fun replace(
        customers: List<SampleCustomer>,
        appointments: List<SampleAppointment>,
        by: String,
    ) {
        replacements++
        this.customers.clear()
        this.appointments.clear()
        this.customers += customers
        this.appointments += appointments
        this.by = by
    }
}
