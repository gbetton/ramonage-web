package com.gbetton.ramonage.feature.route

import com.gbetton.ramonage.feature.address.AddressServiceException
import com.gbetton.ramonage.feature.appointment.AppointmentCustomer
import com.gbetton.ramonage.feature.appointment.AppointmentFields
import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.location.Coordinates
import com.gbetton.ramonage.feature.location.Geocoder
import com.gbetton.ramonage.feature.location.RoadLine
import com.gbetton.ramonage.testing.json
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.put
import java.time.Instant
import java.util.UUID

// Each test starts without settings: the in-memory store is part of the context.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@WebMvcTest(RouteController::class)
@WithAppSecurity
@Import(RouteControllerTest.Config::class)
class RouteControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val geocoder: Geocoder,
    @Autowired private val dayRoutes: DayRoutes,
    @Autowired private val mapTiles: MapTiles,
) {
    @TestConfiguration
    class Config {
        @Bean
        fun routeSettingsStore(): RouteSettingsStore = InMemoryRouteSettingsStore()

        @Bean
        fun geocoder(): Geocoder = mockk()

        @Bean
        fun dayRoutes(): DayRoutes = mockk()

        @Bean
        fun mapTiles(): MapTiles = mockk()
    }

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "Admin@Example.com") }
    private val home = Coordinates(45.8992, 6.1294)
    private val rumilly = Coordinates(45.8667, 5.9442)

    /** An appointment of Thursday 10 December 2026, at Élise Martin's in Rumilly. */
    private val visit =
        AppointmentCustomer(
            UUID.randomUUID(),
            "Élise",
            "Martin",
            "06 39 98 00 00",
            "4 Rue Verte 74150 Rumilly",
            hasEmail = true,
        ).let {
            StoredAppointment(
                UUID.randomUUID(),
                AppointmentFields(it.id, Instant.parse("2026-12-10T10:00:00Z"), 30, null),
                it,
            )
        }

    @Test
    fun `has no departure address until the administrator enters one, located when saved`() {
        mockMvc.get("/api/route-settings") { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.departureAddress") { doesNotExist() }
        }
        every { geocoder.locate("20 Rue de la Paix 74000 Annecy") } returns home

        mockMvc
            .put(
                "/api/route-settings",
            ) { json(mockMvc, admin, """{"departureAddress": " 20 Rue de la Paix 74000 Annecy "}""") }
            .andExpect {
                status { isOk() }
                jsonPath("$.departureAddress") { value("20 Rue de la Paix 74000 Annecy") }
            }
        mockMvc.put("/api/route-settings") { json(mockMvc, admin, """{"departureAddress": "  "}""") }.andExpect {
            jsonPath("$.departureAddress") { doesNotExist() }
        }
    }

    @Test
    fun `saves nothing while the geocoding service does not answer`() {
        every { geocoder.locate(any()) } throws AddressServiceException(IllegalStateException("timeout"))

        mockMvc
            .put(
                "/api/route-settings",
            ) { json(mockMvc, admin, """{"departureAddress": "20 Rue de la Paix"}""") }
            .andExpect {
                status { isServiceUnavailable() }
            }
        mockMvc
            .get(
                "/api/route-settings",
            ) { with(admin) }
            .andExpect { jsonPath("$.departureAddress") { doesNotExist() } }
    }

    @Test
    fun `gives the route of a day`() {
        every {
            dayRoutes.of(
                "admin@example.com",
                Instant.parse("2026-12-09T23:00:00Z"),
                Instant.parse("2026-12-10T23:00:00Z"),
            )
        } returns
            DayRoute(
                Departure("20 Rue de la Paix 74000 Annecy", home),
                listOf(RouteStop(visit, rumilly), RouteStop(visit, null)),
                RoadLine(30_000.0, 1_800.0, listOf(home, rumilly, home)),
            )

        mockMvc
            .get("/api/day-route?from=2026-12-09T23:00:00Z&to=2026-12-10T23:00:00Z") { with(admin) }
            .andExpect {
                status { isOk() }
                jsonPath("$.departure.address") { value("20 Rue de la Paix 74000 Annecy") }
                jsonPath("$.departure.location.latitude") { value(45.8992) }
                jsonPath("$.stops[0].appointment.customer.lastName") { value("Martin") }
                jsonPath("$.stops[0].location.longitude") { value(5.9442) }
                jsonPath("$.stops[1].location") { doesNotExist() }
                jsonPath("$.road.meters") { value(30_000.0) }
                jsonPath("$.road.line[1][0]") { value(5.9442) }
            }
    }

    @Test
    fun `refuses a period that is not a day`() {
        every { dayRoutes.of(any(), any(), any()) } throws InvalidDayException()

        mockMvc.get("/api/day-route?from=2026-12-11T00:00:00Z&to=2026-12-10T00:00:00Z") { with(admin) }.andExpect {
            status { isBadRequest() }
        }
    }

    @Test
    fun `gives the route of a day without its road when asked`() {
        every {
            dayRoutes.of(
                "admin@example.com",
                Instant.parse("2026-12-09T23:00:00Z"),
                Instant.parse("2026-12-10T23:00:00Z"),
                false,
            )
        } returns
            DayRoute(
                Departure("20 Rue de la Paix 74000 Annecy", home),
                listOf(RouteStop(visit, rumilly)),
                null,
            )

        mockMvc
            .get("/api/day-route?from=2026-12-09T23:00:00Z&to=2026-12-10T23:00:00Z&road=false") { with(admin) }
            .andExpect {
                status { isOk() }
                jsonPath("$.departure.address") { value("20 Rue de la Paix 74000 Annecy") }
                jsonPath("$.stops[0].appointment.customer.lastName") { value("Martin") }
                jsonPath("$.road") { doesNotExist() }
            }
    }

    @Test
    fun `gives a tile of the map, kept a week by the browser`() {
        every { mapTiles.tile(11, 1058, 726) } returns byteArrayOf(-119, 80, 78, 71)
        every { mapTiles.tile(20, 0, 0) } throws InvalidTileException()
        every { mapTiles.tile(0, 0, 0) } throws MapServiceException(IllegalStateException("timeout"))

        mockMvc.get("/api/map-tiles/11/1058/726") { with(admin) }.andExpect {
            status { isOk() }
            content { contentType("image/png") }
            content { bytes(byteArrayOf(-119, 80, 78, 71)) }
            header { string("Cache-Control", "max-age=604800, private") }
        }
        mockMvc.get("/api/map-tiles/20/0/0") { with(admin) }.andExpect { status { isBadRequest() } }
        mockMvc.get("/api/map-tiles/0/0/0") { with(admin) }.andExpect { status { isServiceUnavailable() } }
    }

    @Test
    fun `needs to be signed in`() {
        mockMvc.get("/api/day-route?from=2026-12-10T00:00:00Z&to=2026-12-11T00:00:00Z").andExpect {
            status { isUnauthorized() }
        }
    }
}
