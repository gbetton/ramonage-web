package com.gbetton.ramonage.feature.history

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.time.Instant
import java.util.UUID

@WebMvcTest(HistoryController::class)
@WithAppSecurity
@Import(InMemoryChangeLogConfig::class)
class HistoryControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired changes: ChangeLog,
) {
    private val changes = changes as InMemoryChangeLog

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    @BeforeEach
    fun forgetTheChanges() {
        changes.changes.clear()
        changes.syncs.clear()
    }

    @Test
    fun `lists the latest changes first, with the fields changed and the result of the synchronization`() {
        changes.add(
            Change(
                subject = ChangeSubject.CUSTOMER,
                recordId = UUID.randomUUID(),
                customerName = "Élise Martin",
                action = ChangeAction.UPDATE,
                changedFields = setOf(ChangedField.PHONE, ChangedField.ADDRESS),
                by = "secretariat@example.com",
            ),
        )
        changes.syncs[1] = SyncResult.FAILED
        changes.add(
            Change(
                subject = ChangeSubject.APPOINTMENT,
                recordId = UUID.randomUUID(),
                customerName = "Camille Durand",
                action = ChangeAction.UPDATE,
                changedFields = setOf(ChangedField.STARTS_AT),
                time = AppointmentTime(Instant.parse("2026-12-11T13:00:00Z"), 60),
                previousTime = AppointmentTime(Instant.parse("2026-12-10T08:00:00Z"), 60),
                by = "admin@example.com",
            ),
        )

        mockMvc.get("/api/history") { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(2) }
            jsonPath("$[0].id") { value("change-2") }
            jsonPath("$[0].subject") { value("appointment") }
            jsonPath("$[0].customerName") { value("Camille Durand") }
            jsonPath("$[0].action") { value("update") }
            jsonPath("$[0].changedFields[0]") { value("startsAt") }
            jsonPath("$[0].startsAt") { value("2026-12-11T13:00:00Z") }
            jsonPath("$[0].durationMinutes") { value(60) }
            jsonPath("$[0].previousStartsAt") { value("2026-12-10T08:00:00Z") }
            jsonPath("$[0].previousDurationMinutes") { value(60) }
            jsonPath("$[0].sync") { doesNotExist() }
            jsonPath("$[0].doneBy") { value("admin@example.com") }
            jsonPath("$[0].doneAt") { exists() }
            jsonPath("$[1].subject") { value("customer") }
            jsonPath("$[1].changedFields[0]") { value("phone") }
            jsonPath("$[1].changedFields[1]") { value("address") }
            jsonPath("$[1].startsAt") { doesNotExist() }
            jsonPath("$[1].sync") { value("failed") }
        }
    }

    @Test
    fun `is closed to anybody who is not signed in`() {
        mockMvc.get("/api/history").andExpect { status { isUnauthorized() } }
    }
}
