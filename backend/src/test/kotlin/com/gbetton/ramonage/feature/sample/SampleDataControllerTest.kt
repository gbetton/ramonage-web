package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.location.Coordinates
import com.gbetton.ramonage.feature.route.Departure
import com.gbetton.ramonage.feature.route.InMemoryRouteSettingsStore
import com.gbetton.ramonage.feature.route.RouteSettingsStore
import com.gbetton.ramonage.testing.json
import com.ninjasquad.springmockk.MockkBean
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post

private val admin = oidcLogin().idToken { it.claim("email", "Admin@Example.com") }

private const val REQUEST = """{"customerCount":20,"maxKilometers":30,"withAppointments":true,"days":60,
    "callbackRequestsToHandle":5,"callbackRequestsHandled":10}"""

private const val NO_CALLBACK = """"callbackRequestsToHandle":0,"callbackRequestsHandled":0"""

@TestConfiguration
class InMemorySampleDataConfig {
    @Bean
    fun routeSettingsStore(): RouteSettingsStore = InMemoryRouteSettingsStore()

    @Bean
    fun sampleRunStore(): SampleRunStore = InMemorySampleRunStore()
}

// Each test starts with no departure and no generation: the in-memory stores are part of the context.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@WebMvcTest(SampleDataController::class)
@WithAppSecurity
@Import(InMemorySampleDataConfig::class)
@TestPropertySource(properties = ["ramonage.instance.id=test"])
class SampleDataControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val routeSettings: RouteSettingsStore,
    @Autowired private val runs: SampleRunStore,
) {
    @MockkBean(relaxUnitFun = true)
    private lateinit var dispatcher: BackgroundDispatcher

    private fun withDeparture(location: Coordinates? = Coordinates(45.9, 6.12)) {
        // The primary administrator's: see WithAppSecurity.
        routeSettings.save("admin@example.com", Departure("20 Rue de la Paix 74000 Annecy", location))
    }

    @Test
    fun `tells the departure and the latest generations, the most recent first`() {
        withDeparture()
        runs.add(SampleRequest(20, 30, withAppointments = true, days = 60), "admin@example.com")
        val last = runs.add(SampleRequest(0, 10, withAppointments = true, days = 7), "secretariat@example.com")

        mockMvc.get("/api/sample-data") { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.departure") { value("20 Rue de la Paix 74000 Annecy") }
            jsonPath("$.runs.length()") { value(2) }
            jsonPath("$.runs[0].id") { value(last.id.toString()) }
            jsonPath("$.runs[0].customerCount") { value(0) }
            jsonPath("$.runs[0].requestedBy") { value("secretariat@example.com") }
            jsonPath("$.runs[0].state") { value("PENDING") }
            jsonPath("$.runs[0].customersAdded") { value(0) }
            jsonPath("$.runs[0].failure") { doesNotExist() }
        }
    }

    @Test
    fun `tells no departure when there is none, or when it is not on the map`() {
        mockMvc.get("/api/sample-data") { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.departure") { doesNotExist() }
            jsonPath("$.runs.length()") { value(0) }
        }
        withDeparture(location = null)
        mockMvc.get("/api/sample-data") { with(admin) }.andExpect { jsonPath("$.departure") { doesNotExist() } }
    }

    @Test
    fun `starts a generation in the background, on behalf of the administrator`() {
        withDeparture()

        mockMvc.post("/api/sample-data/runs") { json(mockMvc, admin, REQUEST) }.andExpect {
            status { isAccepted() }
            jsonPath("$.state") { value("PENDING") }
            jsonPath("$.maxKilometers") { value(30) }
            jsonPath("$.callbackRequestsToHandle") { value(5) }
            jsonPath("$.callbackRequestsHandled") { value(10) }
            jsonPath("$.callbackRequestsAdded") { value(0) }
            // In lower case, as the administrators are kept.
            jsonPath("$.requestedBy") { value("admin@example.com") }
        }

        assertEquals(
            SampleRequest(20, 30, true, 60, SampleCallbackCount(toHandle = 5, handled = 10)),
            runs.latest(1).single().request,
        )
        verify { dispatcher.dispatch(BackgroundWork.SAMPLE_DATA) }
    }

    @Test
    fun `refuses without a departure on the map`() {
        withDeparture(location = null)

        mockMvc.post("/api/sample-data/runs") { json(mockMvc, admin, REQUEST) }.andExpect { status { isConflict() } }

        assertEquals(0, runs.latest(10).size)
        verify(exactly = 0) { dispatcher.dispatch(any()) }
    }

    @Test
    fun `refuses values out of their limits, and a generation with nothing to do`() {
        withDeparture()
        listOf(
            """{"customerCount":201,"maxKilometers":30,"withAppointments":true,"days":60,$NO_CALLBACK}""",
            """{"customerCount":-1,"maxKilometers":30,"withAppointments":true,"days":60,$NO_CALLBACK}""",
            """{"customerCount":20,"maxKilometers":0,"withAppointments":true,"days":60,$NO_CALLBACK}""",
            """{"customerCount":20,"maxKilometers":101,"withAppointments":true,"days":60,$NO_CALLBACK}""",
            """{"customerCount":20,"maxKilometers":30,"withAppointments":true,"days":181,$NO_CALLBACK}""",
            """{"customerCount":0,"maxKilometers":30,"withAppointments":false,"days":60,$NO_CALLBACK}""",
            REQUEST.replace("\"callbackRequestsToHandle\":5", "\"callbackRequestsToHandle\":51"),
            REQUEST.replace("\"callbackRequestsHandled\":10", "\"callbackRequestsHandled\":-1"),
        ).forEach { body ->
            mockMvc.post("/api/sample-data/runs") { json(mockMvc, admin, body) }.andExpect { status { isBadRequest() } }
        }

        assertEquals(0, runs.latest(10).size)
    }

    @Test
    fun `accepts callback requests alone`() {
        withDeparture()
        val body =
            """{"customerCount":0,"maxKilometers":30,"withAppointments":false,"days":60,
                "callbackRequestsToHandle":1,"callbackRequestsHandled":0}"""

        mockMvc.post("/api/sample-data/runs") { json(mockMvc, admin, body) }.andExpect { status { isAccepted() } }
    }

    @Test
    fun `answers 401 to nobody signed in`() {
        mockMvc.get("/api/sample-data").andExpect { status { isUnauthorized() } }
    }
}

@WebMvcTest(SampleDataController::class)
@WithAppSecurity
@Import(InMemorySampleDataConfig::class)
@TestPropertySource(properties = ["ramonage.instance.id=production"])
class SampleDataControllerOnProductionTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val runs: SampleRunStore,
) {
    @MockkBean(relaxUnitFun = true)
    private lateinit var dispatcher: BackgroundDispatcher

    @Test
    fun `refuses everything on the production instance`() {
        mockMvc.get("/api/sample-data") { with(admin) }.andExpect { status { isForbidden() } }
        mockMvc.post("/api/sample-data/runs") { json(mockMvc, admin, REQUEST) }.andExpect { status { isForbidden() } }

        assertEquals(0, runs.latest(10).size)
        verify(exactly = 0) { dispatcher.dispatch(any()) }
    }
}
