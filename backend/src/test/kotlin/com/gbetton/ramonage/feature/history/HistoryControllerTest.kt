package com.gbetton.ramonage.feature.history

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import org.junit.jupiter.api.Assertions.assertEquals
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
        changes.retrying.clear()
        changes.lastFilter = null
    }

    @Test
    fun `lists the latest changes first, with the fields changed and the result of the synchronization`() {
        changes.add(
            Change(
                subject = ChangeSubject.CUSTOMER,
                recordId = UUID.randomUUID(),
                customerId = UUID.randomUUID(),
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
                customerId = UUID.randomUUID(),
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
    fun `tells which appointment failed, and whether it waits to be sent again`() {
        val appointment = UUID.randomUUID()
        val customer = UUID.randomUUID()
        repeat(2) {
            changes.add(
                Change(
                    ChangeSubject.APPOINTMENT,
                    appointment,
                    customer,
                    "Hugo Roux",
                    ChangeAction.CREATE,
                    by = "a@b.fr",
                ),
            )
            changes.syncs[it + 1L] = SyncResult.FAILED
        }
        changes.retrying += 2

        mockMvc.get("/api/history") { with(admin) }.andExpect {
            jsonPath("$[0].appointmentId") { value(appointment.toString()) }
            jsonPath("$[0].retrying") { value(true) }
            jsonPath("$[1].sync") { value("failed") }
            jsonPath("$[1].retrying") { doesNotExist() }
        }
    }

    @Test
    fun `reads the filters, the days in the time of France`() {
        mockMvc
            .get("/api/history") {
                with(admin)
                param("from", "2026-12-01")
                param("to", "2026-12-10")
                param("subject", "appointment")
                param("customer", " Durand ")
                param("action", "move")
                param("sync", "none")
                param("by", "secretariat")
            }.andExpect { status { isOk() } }

        assertEquals(
            HistoryFilter(
                from = Instant.parse("2026-11-30T23:00:00Z"),
                until = Instant.parse("2026-12-10T23:00:00Z"),
                subject = ChangeSubject.APPOINTMENT,
                customer = "Durand",
                action = ActionFilter.MOVE,
                sync = SyncFilter.NONE,
                by = "secretariat",
            ),
            changes.lastFilter,
        )
    }

    @Test
    fun `tells which changes are about a customer deleted since, and finds them`() {
        val deleted = UUID.randomUUID()
        changes.add(Change(ChangeSubject.CUSTOMER, deleted, deleted, "Hugo Roux", ChangeAction.CREATE, by = "a@b.fr"))
        changes.forgetNameOf(deleted)
        // Written before the customer of each change was kept.
        changes.add(
            Change(ChangeSubject.APPOINTMENT, UUID.randomUUID(), null, "", ChangeAction.DELETE, by = "a@b.fr"),
        )

        mockMvc
            .get("/api/history") {
                with(admin)
                param("customerDeleted", "true")
            }.andExpect {
                status { isOk() }
                jsonPath("$[0].customerName") { value("") }
                jsonPath("$[0].customerDeleted") { doesNotExist() }
                jsonPath("$[1].customerName") { value("") }
                jsonPath("$[1].customerDeleted") { value(true) }
            }
        assertEquals(HistoryFilter(customerDeleted = true), changes.lastFilter)
        mockMvc.get("/api/history/suggestions") { with(admin) }.andExpect {
            jsonPath("$.customers") { isEmpty() }
            jsonPath("$.customersDeleted") { value(true) }
        }
    }

    @Test
    fun `ignores the empty text filters`() {
        mockMvc
            .get("/api/history") {
                with(admin)
                param("customer", "  ")
                param("by", "")
            }.andExpect { status { isOk() } }

        assertEquals(HistoryFilter(), changes.lastFilter)
    }

    @Test
    fun `refuses an unknown filter value`() {
        listOf("subject" to "absence", "action" to "moved", "sync" to "pending").forEach { (name, value) ->
            mockMvc
                .get("/api/history") {
                    with(admin)
                    param(name, value)
                }.andExpect { status { isBadRequest() } }
        }
    }

    @Test
    fun `suggests the customers and administrators of the history`() {
        listOf("Élise Martin" to "secretariat@example.com", "Camille Durand" to "admin@example.com").forEach {
            val customer = UUID.randomUUID()
            changes.add(
                Change(ChangeSubject.CUSTOMER, customer, customer, it.first, ChangeAction.CREATE, by = it.second),
            )
        }

        mockMvc.get("/api/history/suggestions") { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.customers[0]") { value("Camille Durand") }
            jsonPath("$.customers[1]") { value("Élise Martin") }
            jsonPath("$.customersDeleted") { value(false) }
            jsonPath("$.admins[0]") { value("admin@example.com") }
        }
    }

    @Test
    fun `is closed to anybody who is not signed in`() {
        mockMvc.get("/api/history").andExpect { status { isUnauthorized() } }
        mockMvc.get("/api/history/suggestions").andExpect { status { isUnauthorized() } }
    }
}
