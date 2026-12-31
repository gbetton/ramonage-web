package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.feature.appointment.AppointmentCustomer
import com.gbetton.ramonage.feature.appointment.AppointmentFields
import com.gbetton.ramonage.feature.appointment.AppointmentStore
import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.availability.Availability
import com.gbetton.ramonage.feature.availability.OfferedDay
import com.gbetton.ramonage.feature.availability.OfferedSlot
import com.gbetton.ramonage.feature.services.InMemoryServiceDurationStore
import com.gbetton.ramonage.feature.services.ServiceDurationSettings
import com.gbetton.ramonage.feature.services.ServiceKind
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

class AppointmentRequestsTest {
    private val store = mockk<AppointmentRequestStore>()
    private val availability = mockk<Availability>()
    private val appointments = mockk<AppointmentStore>()
    private val events = mutableListOf<Any>()
    private val requests =
        AppointmentRequests(
            store,
            availability,
            ServiceDurationSettings(InMemoryServiceDurationStore()),
            appointments,
        ) { events += it }

    private val customerId = UUID.randomUUID()
    private val slot = Instant.parse("2027-01-14T08:00:00Z")
    private val nextDay = Instant.parse("2027-01-15T08:00:00Z")
    private val offered =
        listOf(
            OfferedDay(LocalDate.of(2027, 1, 14), listOf(OfferedSlot(slot, 180))),
            OfferedDay(LocalDate.of(2027, 1, 15), listOf(OfferedSlot(nextDay, 180))),
        )
    private val both = AppointmentRequest(ServiceKind.entries.toSet(), listOf(nextDay, slot))

    @Test
    fun `sends a request for slots with room for all its services, in order of preference`() {
        // 1 hour for the sweeping and 2 hours for the roof.
        every { availability.offered(180) } returns offered
        every { store.insert(customerId, both) } returns true

        requests.send(customerId, both)

        verify(exactly = 1) { store.insert(customerId, both) }
        assertEquals(listOf<Any>(AppointmentRequested), events)
    }

    @Test
    fun `trims the message, and drops an empty one`() {
        every { availability.offered(180) } returns offered
        every { store.insert(customerId, any()) } returns true

        requests.send(customerId, both.copy(message = "  Le portail est au fond.\nMerci "))
        requests.send(customerId, both.copy(message = " \n"))

        verifyOrder {
            store.insert(customerId, both.copy(message = "Le portail est au fond.\nMerci"))
            store.insert(customerId, both)
        }
    }

    @Test
    fun `refuses the request when one of its slots is not offered any more`() {
        every { availability.offered(180) } returns offered

        val taken = both.copy(slots = listOf(slot, slot.plusSeconds(1800)))
        assertThrows<SlotNotOfferedException> { requests.send(customerId, taken) }
        verify(exactly = 0) { store.insert(any(), any()) }
        assertEquals(emptyList<Any>(), events)
    }

    @Test
    fun `refuses a second waiting request`() {
        every { availability.offered(180) } returns offered
        every { store.insert(customerId, both) } returns false

        assertThrows<RequestAlreadyWaitingException> { requests.send(customerId, both) }
        assertEquals(emptyList<Any>(), events)
    }

    @Test
    fun `cancels the waiting request`() {
        every { store.cancel(customerId) } returns true

        requests.cancel(customerId)

        verify(exactly = 1) { store.cancel(customerId) }
    }

    @Test
    fun `cancels nothing once answered, and accepts that nothing waits any more`() {
        every { store.cancel(customerId) } returns false
        for (state in listOf(RequestState.ACCEPTED, RequestState.REFUSED)) {
            every { store.findLatest(customerId) } returns StoredAppointmentRequest(both, state)
            assertThrows<RequestAnsweredException> { requests.cancel(customerId) }
        }

        every { store.findLatest(customerId) } returns StoredAppointmentRequest(both, RequestState.CANCELLED)
        requests.cancel(customerId)
        every { store.findLatest(customerId) } returns null
        requests.cancel(customerId)
    }

    @Test
    fun `shows the last request while it waits or once refused only, each slot with its end`() {
        val slots = listOf(nextDay, slot).map { OfferedSlot(it, it.plusSeconds(3 * 3600)) }
        for (state in RequestState.entries) {
            every { store.findLatest(customerId) } returns
                StoredAppointmentRequest(both.copy(message = "Merci"), state)
            val shown = state == RequestState.WAITING || state == RequestState.REFUSED
            assertEquals(
                ShownRequest(state, both.services, slots, "Merci").takeIf { shown },
                requests.shownTo(customerId),
            )
        }
        every { store.findLatest(customerId) } returns null
        assertNull(requests.shownTo(customerId))
    }

    @Test
    fun `tells the administrators which slots of a waiting request can still be given`() {
        val waiting = WaitingAppointmentRequest(UUID.randomUUID(), camille(), both.copy(slots = SLOTS), SENT_AT)
        val (past, taken, free) = SLOTS
        requests.clock = Clock.fixed(past, ZoneOffset.UTC)
        every { store.findWaiting() } returns listOf(waiting)
        // The slots last 3 hours, as the two services: the first two appointments only touch the free one.
        val agenda = listOf(free.minusSeconds(3600), free.plusSeconds(3 * 3600), taken.plusSeconds(2 * 3600))
        every { appointments.findBetween(taken.minusSeconds(24 * 3600), free.plusSeconds(3 * 3600)) } returns
            agenda.map { StoredAppointment(UUID.randomUUID(), AppointmentFields(customerId, it, 60, null), camille()) }

        assertEquals(
            listOf(
                RequestToAnswer(
                    waiting,
                    durationMinutes = 180,
                    listOf(
                        RequestedSlot(OfferedSlot(past, 180), RequestedSlotState.PAST),
                        RequestedSlot(OfferedSlot(taken, 180), RequestedSlotState.TAKEN),
                        RequestedSlot(OfferedSlot(free, 180), RequestedSlotState.FREE),
                    ),
                ),
            ),
            requests.toAnswer(),
        )
    }

    @Test
    fun `reads the agenda once for all the requests, and not at all without a slot to come`() {
        val waiting = WaitingAppointmentRequest(UUID.randomUUID(), camille(), both.copy(slots = SLOTS), SENT_AT)
        every { store.findWaiting() } returns listOf(waiting, waiting.copy(id = UUID.randomUUID()))
        every { appointments.findBetween(any(), any()) } returns emptyList()

        requests.clock = Clock.fixed(SLOTS.last(), ZoneOffset.UTC)
        assertEquals(setOf(RequestedSlotState.PAST), statesOfAll())
        verify(exactly = 0) { appointments.findBetween(any(), any()) }

        requests.clock = Clock.fixed(SENT_AT, ZoneOffset.UTC)
        assertEquals(setOf(RequestedSlotState.FREE), statesOfAll())
        verify(exactly = 1) { appointments.findBetween(any(), any()) }
    }

    private fun statesOfAll() =
        requests
            .toAnswer()
            .flatMap { it.slots }
            .map { it.state }
            .toSet()

    private fun camille() =
        AppointmentCustomer(
            customerId,
            "Camille",
            "Durand",
            "06 39 98 00 01",
            "12 Rue des Lilas 74000 Annecy",
            hasEmail = true,
        )

    private companion object {
        val SENT_AT: Instant = Instant.parse("2026-12-20T09:00:00Z")
        val SLOTS = listOf("14", "15", "16").map { Instant.parse("2027-01-${it}T08:00:00Z") }
    }
}
