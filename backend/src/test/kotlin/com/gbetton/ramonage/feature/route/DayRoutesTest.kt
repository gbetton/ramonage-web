package com.gbetton.ramonage.feature.route

import com.gbetton.ramonage.feature.appointment.AppointmentCustomer
import com.gbetton.ramonage.feature.appointment.AppointmentFields
import com.gbetton.ramonage.feature.appointment.AppointmentStore
import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.location.Coordinates
import com.gbetton.ramonage.feature.location.CustomerLocationStore
import com.gbetton.ramonage.feature.location.RequestPace
import com.gbetton.ramonage.feature.location.RoadChoice
import com.gbetton.ramonage.feature.location.RoadLine
import com.gbetton.ramonage.feature.location.RoadRoutes
import com.gbetton.ramonage.feature.location.RouteServiceException
import com.gbetton.ramonage.feature.planning.InMemoryPlanningSettingsStore
import com.gbetton.ramonage.feature.planning.PlanningSettings
import com.gbetton.ramonage.feature.planning.Travel
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Duration
import java.time.Instant
import java.util.UUID

class DayRoutesTest {
    private val settings = InMemoryRouteSettingsStore()
    private val appointments = mockk<AppointmentStore>()
    private val locations = mockk<CustomerLocationStore>()
    private val routes = mockk<RoadRoutes>()
    private val pace = RequestPace(Duration.ZERO)
    private val planning = InMemoryPlanningSettingsStore()
    private val dayRoutes = DayRoutes(settings, appointments, locations, routes, pace, planning)

    private val from = Instant.parse("2026-12-09T23:00:00Z")
    private val to = Instant.parse("2026-12-10T23:00:00Z")
    private val home = Coordinates(45.8992, 6.1294)
    private val rumilly = Coordinates(45.8667, 5.9442)
    private val thones = Coordinates(45.8814, 6.3253)
    private val durand = visit("Durand", "2026-12-10T08:00:00Z")
    private val martin = visit("Martin", "2026-12-10T10:00:00Z")
    private val roux = visit("Roux", "2026-12-10T13:00:00Z")
    private val toRumilly = RoadLine(30_000.0, 1_800.0, listOf(home, Coordinates(45.88, 6.0), rumilly))
    private val toThones = RoadLine(40_000.0, 2_400.0, listOf(rumilly, thones))
    private val back = RoadLine(20_000.0, 1_200.0, listOf(thones, home))

    @AfterEach
    fun stop() = pace.close()

    private fun visit(
        lastName: String,
        startsAt: String,
    ): StoredAppointment {
        val customer =
            AppointmentCustomer(
                UUID.randomUUID(),
                null,
                lastName,
                "06 39 98 00 00",
                "1 Rue $lastName 74000 Annecy",
                hasEmail = true,
            )
        return StoredAppointment(
            UUID.randomUUID(),
            AppointmentFields(customer.id, Instant.parse(startsAt), 60, null),
            customer,
        )
    }

    private fun day(vararg located: Pair<StoredAppointment, Coordinates>) {
        every { appointments.findBetween(from, to) } returns listOf(durand, martin, roux)
        every { locations.locationsOf(any()) } returns
            located.associate { (visit, place) -> visit.customer.id to place }
    }

    @Test
    fun `goes from the departure to the customers located, in order, and back`() {
        settings.departures["admin@example.com"] = Departure("20 Rue de la Paix 74000 Annecy", home)
        day(martin to rumilly, roux to thones)
        every { routes.line(home, rumilly, RoadChoice.SHORTEST) } returns toRumilly
        every { routes.line(rumilly, thones, RoadChoice.SHORTEST) } returns toThones
        every { routes.line(thones, home, RoadChoice.SHORTEST) } returns back

        val route = dayRoutes.of("admin@example.com", from, to)

        assertEquals(listOf(RouteStop(durand, null), RouteStop(martin, rumilly), RouteStop(roux, thones)), route.stops)
        assertEquals(
            RoadLine(90_000.0, 5_400.0, listOf(home, Coordinates(45.88, 6.0), rumilly, thones, home)),
            route.road,
        )
        assertEquals(home, route.departure?.location)
    }

    @Test
    fun `gives the same departure and stops without the road, without calling the routing service`() {
        settings.departures["admin@example.com"] = Departure("20 Rue de la Paix 74000 Annecy", home)
        day(martin to rumilly, roux to thones)

        val route = dayRoutes.of("admin@example.com", from, to, withRoad = false)

        assertEquals(listOf(RouteStop(durand, null), RouteStop(martin, rumilly), RouteStop(roux, thones)), route.stops)
        assertEquals(home, route.departure?.location)
        assertEquals(null, route.road)
        verify(exactly = 0) { routes.line(any(), any(), any()) }
    }

    @Test
    fun `takes the fastest roads when the administrator reads driving times`() {
        settings.departures["admin@example.com"] = Departure("20 Rue de la Paix 74000 Annecy", home)
        planning.save("admin@example.com", PlanningSettings(Travel.TIME))
        day(martin to home)

        assertEquals(RoadLine(0.0, 0.0, listOf(home)), dayRoutes.of("admin@example.com", from, to).road)
        verify(exactly = 0) { routes.line(any(), any(), any()) }
    }

    @Test
    fun `measures each road once, and again one that failed`() {
        settings.departures["admin@example.com"] = Departure("20 Rue de la Paix 74000 Annecy", home)
        planning.save("admin@example.com", PlanningSettings(Travel.TIME))
        day(martin to rumilly)
        val backFromRumilly = RoadLine(30_000.0, 1_800.0, listOf(rumilly, home))
        every { routes.line(home, rumilly, RoadChoice.FASTEST) } returns toRumilly
        every { routes.line(rumilly, home, RoadChoice.FASTEST) } throws
            RouteServiceException(IllegalStateException("timeout")) andThen backFromRumilly

        assertNull(dayRoutes.of("admin@example.com", from, to).road)
        assertEquals(60_000.0, dayRoutes.of("admin@example.com", from, to).road?.meters)
        dayRoutes.of("admin@example.com", from, to)
        verify(exactly = 1) { routes.line(home, rumilly, RoadChoice.FASTEST) }
        verify(exactly = 2) { routes.line(rumilly, home, RoadChoice.FASTEST) }
    }

    @Test
    fun `draws no road without a departure located, or without a customer located`() {
        day(martin to rumilly)
        assertNull(dayRoutes.of("admin@example.com", from, to).road)

        settings.departures["admin@example.com"] = Departure("Lieu-dit inconnu", null)
        assertEquals(Departure("Lieu-dit inconnu", null), dayRoutes.of("admin@example.com", from, to).departure)
        assertNull(dayRoutes.of("admin@example.com", from, to).road)

        settings.departures["admin@example.com"] = Departure("20 Rue de la Paix 74000 Annecy", home)
        day()
        assertNull(dayRoutes.of("admin@example.com", from, to).road)
        verify(exactly = 0) { routes.line(any(), any(), any()) }
    }

    @Test
    fun `refuses a period that is not a day`() {
        assertThrows<InvalidDayException> { dayRoutes.of("admin@example.com", to, from) }
        assertThrows<InvalidDayException> { dayRoutes.of("admin@example.com", from, from.plus(Duration.ofHours(26))) }
    }
}
