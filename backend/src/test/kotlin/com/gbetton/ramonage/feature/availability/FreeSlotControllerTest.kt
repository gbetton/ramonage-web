package com.gbetton.ramonage.feature.availability

import com.gbetton.ramonage.feature.absence.AbsenceFields
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

@WebMvcTest(FreeSlotController::class)
@WithAppSecurity
class FreeSlotControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockkBean
    private lateinit var availability: Availability

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    private val thursday = LocalDate.of(2026, 12, 10)

    @Test
    fun `gives the free slots of each day, with the customers beside them and the absences`() {
        val camille = UUID.randomUUID()
        val changed = UUID.randomUUID()
        val absence = AbsenceFields(thursday, slot = null, text = "Formation")
        val morning = FreeSlot(LocalTime.of(8, 0), listOf(camille), absence = null, suggested = true)
        val afternoon = FreeSlot(LocalTime.of(13, 30), emptyList(), absence, suggested = false)
        every { availability.between(thursday, thursday.plusDays(1), 60, changed) } returns
            listOf(
                FreeDay(
                    thursday,
                    worked = false,
                    morning = FreePeriod(PeriodAvailability.BUSY, listOf(morning)),
                    afternoon = FreePeriod(PeriodAvailability.FREE, listOf(afternoon)),
                ),
            )

        mockMvc
            .get("/api/free-slots?from=2026-12-10&to=2026-12-11&durationMinutes=60&except=$changed") { with(admin) }
            .andExpect {
                status { isOk() }
                content {
                    json(
                        """
                        [{
                          "date": "2026-12-10",
                          "worked": false,
                          "morning": {"availability": "busy", "slots": [
                            {"time": "08:00", "besideCustomerIds": ["$camille"], "suggested": true}
                          ]},
                          "afternoon": {"availability": "free", "slots": [
                            {
                              "time": "13:30", "besideCustomerIds": [], "suggested": false,
                              "absence": {"text": "Formation"}
                            }
                          ]}
                        }]
                        """,
                        JsonCompareMode.STRICT,
                    )
                }
            }
    }

    @Test
    fun `refuses a period or a duration that is not valid`() {
        every { availability.between(any(), any(), any(), any()) } throws InvalidFreeSlotsException()

        for (query in listOf("from=2026-12-10&to=2026-12-10", "from=2026-12-10", "from=a&to=b")) {
            mockMvc.get("/api/free-slots?$query") { with(admin) }.andExpect { status { isBadRequest() } }
        }
    }

    @Test
    fun `is only for the administrators`() {
        mockMvc
            .get("/api/free-slots?from=2026-12-10&to=2026-12-11")
            .andExpect { status { isUnauthorized() } }
    }
}
