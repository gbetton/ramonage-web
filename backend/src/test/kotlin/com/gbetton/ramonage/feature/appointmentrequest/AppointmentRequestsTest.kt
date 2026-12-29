package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.feature.availability.Availability
import com.gbetton.ramonage.feature.availability.OfferedDay
import com.gbetton.ramonage.feature.services.InMemoryServiceDurationStore
import com.gbetton.ramonage.feature.services.ServiceDurationSettings
import com.gbetton.ramonage.feature.services.ServiceKind
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class AppointmentRequestsTest {
    private val store = mockk<AppointmentRequestStore>()
    private val availability = mockk<Availability>()
    private val requests =
        AppointmentRequests(store, availability, ServiceDurationSettings(InMemoryServiceDurationStore()))

    private val customerId = UUID.randomUUID()
    private val slot = Instant.parse("2027-01-14T08:00:00Z")
    private val offered = listOf(OfferedDay(LocalDate.of(2027, 1, 14), listOf(slot)))
    private val both = AppointmentRequest(ServiceKind.entries.toSet(), listOf(slot))

    @Test
    fun `sends a request for a slot with room for all its services`() {
        // 1 hour for the sweeping and 2 hours for the roof.
        every { availability.offered(180) } returns offered
        every { store.insert(customerId, both) } returns true

        requests.send(customerId, both)

        verify(exactly = 1) { store.insert(customerId, both) }
    }

    @Test
    fun `refuses a slot that is not offered any more`() {
        every { availability.offered(180) } returns offered

        val taken = both.copy(slots = listOf(slot.plusSeconds(1800)))
        assertThrows<SlotNotOfferedException> { requests.send(customerId, taken) }
        verify(exactly = 0) { store.insert(any(), any()) }
    }

    @Test
    fun `refuses a second waiting request`() {
        every { availability.offered(180) } returns offered
        every { store.insert(customerId, both) } returns false

        assertThrows<RequestAlreadyWaitingException> { requests.send(customerId, both) }
    }

    @Test
    fun `shows the last request while it waits or once refused only`() {
        for (state in RequestState.entries) {
            val stored = StoredAppointmentRequest(both, state)
            every { store.findLatest(customerId) } returns stored
            val shown = state == RequestState.WAITING || state == RequestState.REFUSED
            assertEquals(stored.takeIf { shown }, requests.shownTo(customerId))
        }
        every { store.findLatest(customerId) } returns null
        assertNull(requests.shownTo(customerId))
    }
}
