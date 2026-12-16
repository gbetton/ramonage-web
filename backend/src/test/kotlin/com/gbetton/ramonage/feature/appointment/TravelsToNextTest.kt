package com.gbetton.ramonage.feature.appointment

import com.gbetton.ramonage.feature.location.Coordinates
import com.gbetton.ramonage.feature.location.CustomerLocationStore
import com.gbetton.ramonage.feature.location.Distances
import com.gbetton.ramonage.feature.location.Route
import com.gbetton.ramonage.feature.location.annecy
import com.gbetton.ramonage.feature.location.seynod
import com.gbetton.ramonage.feature.location.thones
import com.gbetton.ramonage.feature.location.toSeynod
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Duration
import java.time.Instant
import java.util.UUID

class TravelsToNextTest {
    private val legs = mockk<AppointmentLegs>(relaxUnitFun = true)
    private val locations = mockk<CustomerLocationStore>()
    private val distances = mockk<Distances>()
    private val travels = TravelsToNext(legs, locations, distances)

    private val from = Instant.parse("2026-12-06T23:00:00Z")
    private val to = from.plus(Duration.ofDays(7))
    private val camille = UUID.randomUUID()
    private val paul = UUID.randomUUID()
    private val ines = UUID.randomUUID()
    private val toThones = Route(meters = 21000.0, seconds = 1500.0)
    private val first = UUID.randomUUID()
    private val second = UUID.randomUUID()

    @Test
    fun `gives the road kept with the appointment, without measuring it again`() {
        val kept = MeasuredRoad(annecy, seynod, toSeynod)
        every { legs.between(from, to) } returns listOf(AppointmentLeg(first, camille, paul, kept))
        every { locations.locationsOf(setOf(camille, paul)) } returns mapOf(camille to annecy, paul to seynod)
        every { distances.between(emptyList()) } returns emptyList()

        assertEquals(listOf(first to toSeynod), travels.between(from, to))
        verify(exactly = 0) { legs.save(any(), any()) }
    }

    @Test
    fun `measures and keeps a road never measured, or measured between other places`() {
        // Paul has moved since: from Thônes to Seynod.
        val moved = MeasuredRoad(annecy, thones, toThones)
        every { legs.between(from, to) } returns
            listOf(AppointmentLeg(first, camille, paul, moved), AppointmentLeg(second, paul, ines, null))
        every { locations.locationsOf(setOf(camille, paul, ines)) } returns
            mapOf(camille to annecy, paul to seynod, ines to annecy)
        every { distances.between(listOf(annecy to seynod, seynod to annecy)) } returns listOf(toSeynod, toSeynod)

        assertEquals(listOf(first to toSeynod, second to toSeynod), travels.between(from, to))
        verify { legs.save(first, MeasuredRoad(annecy, seynod, toSeynod)) }
        verify { legs.save(second, MeasuredRoad(seynod, annecy, toSeynod)) }
    }

    @Test
    fun `gives no road when an address is not located, nor when the routing service did not answer`() {
        // Inès's new address is not located yet: the road kept to her old one is not shown.
        val old = MeasuredRoad(seynod, thones, toThones)
        every { legs.between(from, to) } returns
            listOf(AppointmentLeg(first, camille, paul, null), AppointmentLeg(second, paul, ines, old))
        every { locations.locationsOf(setOf(camille, paul, ines)) } returns mapOf(camille to annecy, paul to seynod)
        every { distances.between(listOf(annecy to seynod)) } returns listOf(null)

        assertEquals(emptyList<Pair<UUID, Route>>(), travels.between(from, to))
        verify(exactly = 0) { legs.save(any(), any()) }
    }

    @Test
    fun `refuses a period longer than a month`() {
        assertThrows<InvalidAppointmentException> { travels.between(from, from.plus(Duration.ofDays(32))) }
    }
}
