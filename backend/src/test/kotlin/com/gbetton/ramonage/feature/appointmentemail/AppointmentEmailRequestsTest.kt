package com.gbetton.ramonage.feature.appointmentemail

import com.gbetton.ramonage.feature.appointment.AppointmentChanged
import com.gbetton.ramonage.feature.appointment.AppointmentFields
import com.gbetton.ramonage.feature.email.EmailQueue
import com.gbetton.ramonage.feature.services.ServiceKind
import io.mockk.confirmVerified
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class AppointmentEmailRequestsTest {
    private val now = Instant.parse("2027-01-18T09:00:00Z")
    private val emails = mockk<EmailQueue>(relaxed = true)
    private val requests =
        AppointmentEmailRequests(emails).also { it.clock = Clock.fixed(now, ZoneOffset.UTC) }

    private val camille = UUID.randomUUID()
    private val upcoming = AppointmentFields(camille, now.plus(Duration.ofDays(1)), 60, "Sonnez au portail.")
    private val past = upcoming.copy(startsAt = now.minus(Duration.ofDays(1)))

    private fun change(
        before: AppointmentFields?,
        after: AppointmentFields?,
    ) = requests.on(
        AppointmentChanged(
            appointmentId = UUID.randomUUID(),
            customerId = checkNotNull(after ?: before).customerId,
            by = "admin@example.com",
            changeId = 12,
            before = before,
            after = after,
        ),
    )

    @Test
    fun `tells the customer of an upcoming appointment deleted`() {
        change(before = upcoming, after = null)

        verify(exactly = 1) { emails.add("appointment-cancelled", camille, 12) }
        confirmVerified(emails)
    }

    @Test
    fun `tells the customer of an upcoming appointment moved, even with other changes`() {
        change(before = upcoming, after = upcoming.copy(startsAt = now.plusSeconds(1800), durationMinutes = 90))

        verify(exactly = 1) { emails.add("appointment-moved", camille, 12) }
        confirmVerified(emails)
    }

    @Test
    fun `tells only the previous customer when the appointment is given to another one`() {
        val paul = UUID.randomUUID()

        change(before = upcoming, after = upcoming.copy(customerId = paul, startsAt = now.plusSeconds(1800)))

        verify(exactly = 1) { emails.add("appointment-cancelled", camille, 12) }
        confirmVerified(emails)
    }

    @Test
    fun `tells nothing of a new appointment, nor when the customer is expected at the same time`() {
        change(before = null, after = upcoming)
        change(before = upcoming, after = upcoming.copy(notes = null))
        change(before = upcoming, after = upcoming.copy(durationMinutes = 90))
        change(before = upcoming, after = upcoming.copy(services = setOf(ServiceKind.ROOF_CLEANING)))

        confirmVerified(emails)
    }

    @Test
    fun `tells nothing of an appointment that has started, nor of one moved to the past`() {
        change(before = past, after = null)
        change(before = past, after = upcoming)
        change(before = past.copy(startsAt = now), after = null)
        change(before = upcoming, after = past)

        confirmVerified(emails)
    }
}
