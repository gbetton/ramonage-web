package com.gbetton.ramonage.feature.absence

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.testing.json
import com.gbetton.ramonage.testing.withXsrfToken
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import java.time.LocalDate
import java.util.UUID

// Each test starts with no absence: the in-memory store is part of the context.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@WebMvcTest(AbsenceController::class)
@WithAppSecurity
@Import(AbsenceBook::class, AbsenceControllerTest.InMemoryAbsenceStoreConfig::class)
class AbsenceControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val absences: AbsenceBook,
) {
    @TestConfiguration
    class InMemoryAbsenceStoreConfig {
        @Bean
        fun absenceStore(): AbsenceStore = InMemoryAbsenceStore()
    }

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    private val training = AbsenceInput(LocalDate.of(2026, 12, 10), "10:30", "11:30", "Formation")
    private val holiday = AbsenceInput(LocalDate.of(2026, 12, 21), null, null, "Congés")

    @Test
    fun `lists the absences of a period, sorted by day`() {
        absences.create(holiday, "admin@example.com")
        absences.create(training, "admin@example.com")
        absences.create(training.copy(date = LocalDate.of(2027, 1, 4)), "admin@example.com")

        mockMvc
            .get("/api/absences") {
                with(admin)
                param("from", "2026-12-01")
                param("to", "2027-01-01")
            }.andExpect {
                status { isOk() }
                jsonPath("$.length()") { value(2) }
                jsonPath("$[0].id") { exists() }
                jsonPath("$[0].date") { value("2026-12-10") }
                jsonPath("$[0].start") { value("10:30") }
                jsonPath("$[0].end") { value("11:30") }
                jsonPath("$[0].text") { value("Formation") }
                jsonPath("$[1].date") { value("2026-12-21") }
                // A whole day has no times: they are left out rather than null.
                jsonPath("$[1].start") { doesNotExist() }
                jsonPath("$[1].end") { doesNotExist() }
            }
    }

    @Test
    fun `lists every absence from a day on`() {
        absences.create(training, "admin@example.com")
        absences.create(training.copy(date = LocalDate.of(2099, 1, 5)), "admin@example.com")

        mockMvc
            .get("/api/absences") {
                with(admin)
                param("from", "2026-12-11")
            }.andExpect {
                status { isOk() }
                jsonPath("$.length()") { value(1) }
                jsonPath("$[0].date") { value("2099-01-05") }
            }
    }

    @Test
    fun `refuses a period that does not end after it starts`() {
        mockMvc
            .get("/api/absences") {
                with(admin)
                param("from", "2026-12-10")
                param("to", "2026-12-10")
            }.andExpect { status { isBadRequest() } }
    }

    @Test
    fun `adds a whole day`() {
        mockMvc
            .post("/api/absences") { json(mockMvc, admin, """{"date": "2026-12-21", "text": "Congés"}""") }
            .andExpect {
                status { isCreated() }
                jsonPath("$.id") { exists() }
                jsonPath("$.date") { value("2026-12-21") }
                jsonPath("$.text") { value("Congés") }
                jsonPath("$.start") { doesNotExist() }
            }
    }

    @Test
    fun `adds a slot without a text`() {
        mockMvc
            .post("/api/absences") {
                json(mockMvc, admin, """{"date": "2026-12-10", "start": "10:30", "end": "11:30"}""")
            }.andExpect {
                status { isCreated() }
                jsonPath("$.start") { value("10:30") }
                jsonPath("$.end") { value("11:30") }
                jsonPath("$.text") { doesNotExist() }
            }
    }

    @Test
    fun `refuses an absence that is not valid`() {
        listOf(
            """{"date": "2026-12-10", "start": "10:30"}""",
            """{"date": "2026-12-10", "start": "11:30", "end": "10:30"}""",
            """{"date": "2026-12-10", "start": "10:15", "end": "11:30"}""",
            """{"date": "2026-12-10", "text": "${"a".repeat(201)}"}""",
            """{"start": "10:30", "end": "11:30"}""",
            """{"date": "10/12/2026"}""",
        ).forEach { body ->
            mockMvc.post("/api/absences") { json(mockMvc, admin, body) }.andExpect { status { isBadRequest() } }
        }
        mockMvc
            .get("/api/absences") {
                with(admin)
                param("from", "2026-01-01")
            }.andExpect { content { json("[]", JsonCompareMode.STRICT) } }
    }

    @Test
    fun `changes an absence`() {
        val absence = absences.create(training, "admin@example.com")

        mockMvc
            .put("/api/absences/${absence.id}") {
                json(mockMvc, admin, """{"date": "2026-12-11", "text": "Formation toute la journée"}""")
            }.andExpect {
                status { isOk() }
                jsonPath("$.id") { value(absence.id.toString()) }
                jsonPath("$.date") { value("2026-12-11") }
                jsonPath("$.start") { doesNotExist() }
                jsonPath("$.text") { value("Formation toute la journée") }
            }
    }

    @Test
    fun `answers 404 for an unknown absence`() {
        mockMvc
            .put("/api/absences/${UUID.randomUUID()}") { json(mockMvc, admin, """{"date": "2026-12-11"}""") }
            .andExpect { status { isNotFound() } }
        mockMvc
            .delete("/api/absences/${UUID.randomUUID()}") {
                with(admin)
                withXsrfToken(mockMvc)
            }.andExpect { status { isNotFound() } }
    }

    @Test
    fun `deletes an absence`() {
        val absence = absences.create(training, "admin@example.com")

        mockMvc
            .delete("/api/absences/${absence.id}") {
                with(admin)
                withXsrfToken(mockMvc)
            }.andExpect { status { isNoContent() } }

        mockMvc
            .get("/api/absences") {
                with(admin)
                param("from", "2026-01-01")
            }.andExpect { content { json("[]", JsonCompareMode.STRICT) } }
    }

    @Test
    fun `answers 401 when nobody is signed in`() {
        mockMvc.get("/api/absences") { param("from", "2026-01-01") }.andExpect { status { isUnauthorized() } }
    }
}
