package com.gbetton.ramonage.feature.appointment

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.history.ChangeAction
import com.gbetton.ramonage.feature.history.ChangeLog
import com.gbetton.ramonage.feature.history.InMemoryChangeLog
import com.gbetton.ramonage.feature.history.InMemoryChangeLogConfig
import com.gbetton.ramonage.testing.json
import com.gbetton.ramonage.testing.withXsrfToken
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockHttpServletRequestDsl
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import java.time.Instant
import java.util.UUID

// Each test starts with no appointment: the in-memory store is part of the context.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@WebMvcTest(AppointmentController::class)
@WithAppSecurity
@Import(
    AppointmentBook::class,
    AppointmentChanges::class,
    AppointmentControllerTest.InMemoryAppointmentStoreConfig::class,
    InMemoryChangeLogConfig::class,
)
class AppointmentControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val appointments: AppointmentBook,
    @Autowired private val history: ChangeLog,
) {
    @TestConfiguration
    class InMemoryAppointmentStoreConfig {
        @Bean
        fun appointmentStore(): AppointmentStore = InMemoryAppointmentStore(camilleCustomer)
    }

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    private val visit =
        AppointmentInput(camilleCustomer.id, Instant.parse("2026-12-07T08:30:00Z"), 60, "Prévoir l'échelle.")

    // The week of Monday 7 December 2026, in Paris time.
    private fun MockHttpServletRequestDsl.week() {
        param("from", "2026-12-07T00:00:00+01:00")
        param("to", "2026-12-14T00:00:00+01:00")
    }

    private fun body(
        startsAt: String = "2026-12-07T09:30:00+01:00",
        durationMinutes: Int = 60,
        customerId: UUID = camilleCustomer.id,
        more: String = "",
    ) = """{"customerId": "$customerId", "startsAt": "$startsAt", "durationMinutes": $durationMinutes$more}"""

    @Test
    fun `lists the appointments of the week, with their customer`() {
        appointments.create(visit, "admin@example.com")
        appointments.create(visit.copy(startsAt = Instant.parse("2026-12-14T08:30:00Z")), "admin@example.com")

        mockMvc
            .get("/api/appointments") {
                with(admin)
                week()
            }.andExpect {
                status { isOk() }
                jsonPath("$.length()") { value(1) }
                jsonPath("$[0].id") { exists() }
                jsonPath("$[0].startsAt") { value("2026-12-07T08:30:00Z") }
                jsonPath("$[0].durationMinutes") { value(60) }
                jsonPath("$[0].notes") { value("Prévoir l'échelle.") }
                jsonPath("$[0].customer.id") { value(camilleCustomer.id.toString()) }
                jsonPath("$[0].customer.firstName") { value("Camille") }
                jsonPath("$[0].customer.lastName") { value("Durand") }
                jsonPath("$[0].customer.phone") { value("06 12 34 56 78") }
                jsonPath("$[0].customer.hasEmail") { value(true) }
                jsonPath("$[0].customer.address") { value("12 Rue des Lilas 74000 Annecy") }
            }
    }

    @Test
    fun `lists the appointments of a customer, the most recent first`() {
        val past =
            appointments.create(visit.copy(startsAt = Instant.parse("2020-01-06T08:00:00Z")), "admin@example.com")
        val upcoming =
            appointments.create(visit.copy(startsAt = Instant.parse("2099-01-05T08:00:00Z")), "admin@example.com")

        mockMvc.get("/api/customers/${camilleCustomer.id}/appointments") { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(2) }
            jsonPath("$[0].id") { value(upcoming.id.toString()) }
            jsonPath("$[0].startsAt") { value("2099-01-05T08:00:00Z") }
            jsonPath("$[0].durationMinutes") { value(60) }
            jsonPath("$[0].customer.lastName") { value("Durand") }
            jsonPath("$[1].id") { value(past.id.toString()) }
        }
    }

    @Test
    fun `lists no appointment for a customer without any, and 404 for no such customer`() {
        mockMvc.get("/api/customers/${camilleCustomer.id}/appointments") { with(admin) }.andExpect {
            status { isOk() }
            content { json("[]", JsonCompareMode.STRICT) }
        }
        mockMvc
            .get("/api/customers/${UUID.randomUUID()}/appointments") { with(admin) }
            .andExpect { status { isNotFound() } }
        mockMvc.get("/api/customers/${camilleCustomer.id}/appointments").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `gives the next and the most recent appointment of a customer`() {
        val last =
            appointments.create(
                visit.copy(startsAt = Instant.parse("2020-01-06T08:00:00Z")),
                "admin@example.com",
            )
        val next =
            appointments.create(
                visit.copy(startsAt = Instant.parse("2099-01-05T08:00:00Z")),
                "admin@example.com",
            )

        mockMvc.get("/api/customers/${camilleCustomer.id}/appointment-dates") { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.next.id") { value(next.id.toString()) }
            jsonPath("$.next.startsAt") { value("2099-01-05T08:00:00Z") }
            jsonPath("$.last.id") { value(last.id.toString()) }
            jsonPath("$.last.startsAt") { value("2020-01-06T08:00:00Z") }
            jsonPath("$.planned.id") { value(next.id.toString()) }
        }
    }

    @Test
    fun `gives no appointment dates for a customer without any, and 404 for no such customer`() {
        mockMvc.get("/api/customers/${camilleCustomer.id}/appointment-dates") { with(admin) }.andExpect {
            status { isOk() }
            // Left out rather than null.
            content { json("{}", JsonCompareMode.STRICT) }
        }
        mockMvc
            .get("/api/customers/${UUID.randomUUID()}/appointment-dates") { with(admin) }
            .andExpect { status { isNotFound() } }
        mockMvc.get("/api/customers/${camilleCustomer.id}/appointment-dates").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `refuses a period longer than 31 days`() {
        mockMvc
            .get("/api/appointments?from=2026-12-01T00:00:00Z&to=2027-01-02T00:00:00Z") { with(admin) }
            .andExpect { status { isBadRequest() } }
    }

    @Test
    fun `creates an appointment`() {
        mockMvc.post("/api/appointments") { json(mockMvc, admin, body()) }.andExpect {
            status { isCreated() }
            jsonPath("$.startsAt") { value("2026-12-07T08:30:00Z") }
            jsonPath("$.customer.lastName") { value("Durand") }
            jsonPath("$.notes") { doesNotExist() }
        }
        check(appointments.between(visit.startsAt, visit.startsAt.plusSeconds(1)).size == 1)
    }

    @Test
    fun `gives the services of an appointment, always in the same order`() {
        val roof = body(more = """, "services": ["roof-cleaning", "chimney-sweeping"]""")
        mockMvc.post("/api/appointments") { json(mockMvc, admin, roof) }.andExpect {
            status { isCreated() }
            jsonPath("$.services.length()") { value(2) }
            jsonPath("$.services[0]") { value("chimney-sweeping") }
            jsonPath("$.services[1]") { value("roof-cleaning") }
        }
    }

    @Test
    fun `still takes the calls of the Android app that send no service`() {
        mockMvc.post("/api/appointments") { json(mockMvc, admin, body()) }.andExpect {
            status { isCreated() }
            jsonPath("$.services.length()") { value(1) }
            jsonPath("$.services[0]") { value("chimney-sweeping") }
        }
    }

    @Test
    fun `refuses an appointment that is not valid or of no customer`() {
        listOf(
            body(durationMinutes = 0),
            body(startsAt = "2026-12-07T09:15:00+01:00"),
            body(customerId = UUID.randomUUID()),
            body(more = """, "services": []"""),
            body(more = """, "services": ["plumbing"]"""),
            """{"durationMinutes": 60}""",
        ).forEach {
            mockMvc
                .post(
                    "/api/appointments",
                ) { json(mockMvc, admin, it) }
                .andExpect { status { isBadRequest() } }
        }
    }

    @Test
    fun `refuses an appointment over another one`() {
        appointments.create(visit, "admin@example.com")

        mockMvc.post("/api/appointments") { json(mockMvc, admin, body()) }.andExpect { status { isConflict() } }
        val other = appointments.create(visit.copy(startsAt = visit.startsAt.plusSeconds(3600)), "admin@example.com")
        mockMvc
            .put(
                "/api/appointments/${other.id}",
            ) { json(mockMvc, admin, body()) }
            .andExpect { status { isConflict() } }
    }

    @Test
    fun `changes an appointment`() {
        val stored = appointments.create(visit, "admin@example.com")

        mockMvc.put("/api/appointments/${stored.id}") { json(mockMvc, admin, body(durationMinutes = 90)) }.andExpect {
            status { isOk() }
            jsonPath("$.id") { value(stored.id.toString()) }
            jsonPath("$.durationMinutes") { value(90) }
        }
        // Over the slot of the appointment above: still unknown.
        mockMvc
            .put("/api/appointments/${UUID.randomUUID()}") { json(mockMvc, admin, body()) }
            .andExpect { status { isNotFound() } }
    }

    @Test
    fun `deletes an appointment`() {
        val stored = appointments.create(visit, "admin@example.com")

        mockMvc
            .delete("/api/appointments/${stored.id}") {
                with(admin)
                withXsrfToken(mockMvc)
            }.andExpect { status { isNoContent() } }
        mockMvc
            .delete("/api/appointments/${stored.id}") {
                with(admin)
                withXsrfToken(mockMvc)
            }.andExpect { status { isNotFound() } }
        assertEquals(
            listOf(ChangeAction.CREATE to "admin@example.com", ChangeAction.DELETE to "admin@example.com"),
            (history as InMemoryChangeLog).changes.map { it.action to it.by },
        )
    }

    @Test
    fun `answers 401 without signing in`() {
        mockMvc.get("/api/appointments") { week() }.andExpect { status { isUnauthorized() } }
        mockMvc
            .post("/api/appointments") {
                withXsrfToken(mockMvc)
                contentType = MediaType.APPLICATION_JSON
                content = body()
            }.andExpect { status { isUnauthorized() } }
    }
}
