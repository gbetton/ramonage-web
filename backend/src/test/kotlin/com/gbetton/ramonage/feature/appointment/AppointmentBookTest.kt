package com.gbetton.ramonage.feature.appointment

import com.gbetton.ramonage.feature.customer.CustomerDeleting
import com.gbetton.ramonage.feature.customer.UnknownCustomerException
import com.gbetton.ramonage.feature.history.AppointmentTime
import com.gbetton.ramonage.feature.history.Change
import com.gbetton.ramonage.feature.history.ChangeAction
import com.gbetton.ramonage.feature.history.ChangeSubject
import com.gbetton.ramonage.feature.history.ChangedField
import com.gbetton.ramonage.feature.history.InMemoryChangeLog
import com.gbetton.ramonage.feature.services.ServiceKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class AppointmentBookTest {
    private val history = InMemoryChangeLog()
    private val published = mutableListOf<Any>()
    private val store = InMemoryAppointmentStore(camilleCustomer, paulCustomer)
    private val changes = AppointmentChanges(store, history) { published += it }
    private val appointments = AppointmentBook(store, changes)

    private val monday: Instant = Instant.parse("2026-12-07T08:30:00Z")

    private val visit =
        AppointmentInput(
            customerId = camilleCustomer.id,
            startsAt = monday,
            durationMinutes = 60,
            notes = " Prévoir l'échelle. ",
        )

    @Test
    fun `finds the next and the most recent appointment of a customer, the one in progress being the most recent`() {
        // 8 h 30 to 9 h 30 UTC, on Monday; then a week later, and a week before.
        val inProgress = appointments.create(visit, by = "admin@example.com")
        val next = appointments.create(visit.copy(startsAt = monday.plus(Duration.ofDays(7))), by = "admin@example.com")
        appointments.create(visit.copy(startsAt = monday.minus(Duration.ofDays(7))), by = "admin@example.com")
        appointments.clock = Clock.fixed(monday.plusSeconds(30 * 60), ZoneOffset.UTC)

        assertEquals(
            AppointmentDates(
                next = AppointmentDate(next.id, next.fields.startsAt),
                last = AppointmentDate(inProgress.id, monday),
                planned = AppointmentDate(inProgress.id, monday),
            ),
            appointments.datesOf(camilleCustomer.id),
        )
        // At its very start, an appointment is the next one.
        appointments.clock = Clock.fixed(monday, ZoneOffset.UTC)
        assertEquals(AppointmentDate(inProgress.id, monday), appointments.datesOf(camilleCustomer.id).next)
    }

    @Test
    fun `tells a customer about their next visit until it ends, then among the past ones, the most recent first`() {
        val before = appointments.create(visit.copy(startsAt = monday.minus(Duration.ofDays(7))), "admin@example.com")
        val inProgress = appointments.create(visit, by = "admin@example.com")
        val later = appointments.create(visit.copy(startsAt = monday.plus(Duration.ofDays(7))), "admin@example.com")
        val latest = appointments.create(visit.copy(startsAt = monday.plus(Duration.ofDays(14))), "admin@example.com")

        fun visitsAt(now: Instant): CustomerVisits {
            appointments.clock = Clock.fixed(now, ZoneOffset.UTC)
            return appointments.visitsOf(camilleCustomer.id)
        }

        // 8 h 30 to 9 h 30 UTC, on Monday.
        assertEquals(CustomerVisits(next = inProgress, past = listOf(before)), visitsAt(monday.plusSeconds(59 * 60)))
        assertEquals(
            CustomerVisits(next = later, past = listOf(inProgress, before)),
            visitsAt(
                monday.plusSeconds(60 * 60),
            ),
        )
        assertEquals(
            CustomerVisits(next = null, past = listOf(latest, later, inProgress, before)),
            visitsAt(monday.plus(Duration.ofDays(30))),
        )
        assertEquals(CustomerVisits(next = before, past = emptyList()), visitsAt(monday.minus(Duration.ofDays(30))))
    }

    @Test
    fun `publishes each change with its place in the history`() {
        val stored = appointments.create(visit, by = "admin@example.com")
        val longer =
            appointments.update(stored.id, visit.copy(durationMinutes = 90), by = "secretariat@example.com").fields
        appointments.delete(stored.id, by = "admin@example.com")

        fun change(
            changeId: Long,
            by: String,
            before: AppointmentFields?,
            after: AppointmentFields?,
        ) = AppointmentChanged(stored.id, camilleCustomer.id, by, changeId, before, after)
        assertEquals(
            listOf(
                change(1, "admin@example.com", before = null, after = stored.fields),
                change(2, "secretariat@example.com", before = stored.fields, after = longer),
                change(3, "admin@example.com", before = longer, after = null),
            ),
            published,
        )
    }

    @Test
    fun `tells when a customer has no appointment, or does not exist`() {
        assertEquals(
            AppointmentDates(next = null, last = null, planned = null),
            appointments.datesOf(camilleCustomer.id),
        )
        assertThrows<UnknownCustomerException> { appointments.datesOf(UUID.randomUUID()) }
    }

    @Test
    fun `lists the appointments of a customer, the most recent first`() {
        val past = appointments.create(visit.copy(startsAt = monday.minus(Duration.ofDays(30))), "admin@example.com")
        val upcoming = appointments.create(visit.copy(startsAt = monday.plus(Duration.ofDays(7))), "admin@example.com")

        assertEquals(listOf(upcoming, past), appointments.ofCustomer(camilleCustomer.id))
        assertThrows<UnknownCustomerException> { appointments.ofCustomer(UUID.randomUUID()) }
    }

    @Test
    fun `trims the notes before storing the appointment`() {
        val stored = appointments.create(visit, by = "admin@example.com")

        assertEquals(AppointmentFields(camilleCustomer.id, monday, 60, "Prévoir l'échelle."), stored.fields)
        assertEquals(camilleCustomer, stored.customer)
    }

    @Test
    fun `is for chimney sweeping unless told otherwise, and keeps its services when they are not told`() {
        val sweeping = appointments.create(visit, by = "admin@example.com")
        assertEquals(setOf(ServiceKind.CHIMNEY_SWEEPING), sweeping.fields.services)

        val both = ServiceKind.entries.toSet()
        assertEquals(both, appointments.update(sweeping.id, visit.copy(services = both), "a@b.fr").fields.services)
        assertEquals(setOf(ChangedField.SERVICES), history.changes.last().changedFields)
        // As the versions of the Android app that do not know the services change it.
        assertEquals(both, appointments.update(sweeping.id, visit, by = "admin@example.com").fields.services)
        assertThrows<InvalidAppointmentException> {
            appointments.update(sweeping.id, visit.copy(services = emptySet()), by = "admin@example.com")
        }
    }

    @Test
    fun `drops empty notes`() {
        assertNull(appointments.create(visit.copy(notes = "  "), by = "admin@example.com").fields.notes)
    }

    @Test
    fun `lists the appointments that start in the period`() {
        val inside = appointments.create(visit, by = "admin@example.com")
        appointments.create(visit.copy(startsAt = monday.plus(Duration.ofDays(7))), by = "admin@example.com")

        assertEquals(listOf(inside), appointments.between(monday, monday.plus(Duration.ofDays(7))))
    }

    @Test
    fun `refuses a period that is empty or longer than 31 days`() {
        assertThrows<InvalidAppointmentException> { appointments.between(monday, monday) }
        assertThrows<InvalidAppointmentException> { appointments.between(monday, monday.minusSeconds(1)) }
        assertThrows<InvalidAppointmentException> {
            appointments.between(monday, monday.plus(Duration.ofDays(31)).plusSeconds(1))
        }
        assertTrue(appointments.between(monday, monday.plus(Duration.ofDays(31))).isEmpty())
    }

    @Test
    fun `refuses slots that are not of 30 minutes on the hour or the half hour`() {
        listOf(
            visit.copy(durationMinutes = 0),
            visit.copy(durationMinutes = 45),
            visit.copy(durationMinutes = 1470),
            visit.copy(startsAt = monday.plusSeconds(15 * 60)),
            visit.copy(startsAt = monday.plusSeconds(1)),
            visit.copy(startsAt = monday.plusMillis(1)),
        ).forEach { assertThrows<InvalidAppointmentException> { appointments.create(it, by = "admin@example.com") } }
        appointments.create(visit.copy(durationMinutes = 30), by = "admin@example.com")
    }

    @Test
    fun `refuses an appointment that ends another day, in the time of France`() {
        // Tuesday 8 December, 0 h 00 in Paris.
        val tuesday = Instant.parse("2026-12-07T23:00:00Z")
        // 22 h 00 to 1 h 00, and 23 h 00 to midnight.
        listOf(
            visit.copy(startsAt = tuesday.minusSeconds(2 * 3600), durationMinutes = 180),
            visit.copy(startsAt = tuesday.minusSeconds(3600)),
        ).forEach { assertThrows<InvalidAppointmentException> { appointments.create(it, by = "admin@example.com") } }

        // 0 h 00 to 23 h 30, and 22 h 30 to 23 h 30, though it is another day in UTC.
        appointments.create(visit.copy(startsAt = tuesday, durationMinutes = 1410), by = "admin@example.com")
        appointments.create(
            visit.copy(startsAt = tuesday.minusSeconds(90 * 60), durationMinutes = 60),
            by = "admin@example.com",
        )
    }

    @Test
    fun `refuses notes too long, or no such customer`() {
        listOf(
            visit.copy(notes = "a".repeat(2001)),
            visit.copy(customerId = UUID.randomUUID()),
        ).forEach { assertThrows<InvalidAppointmentException> { appointments.create(it, by = "admin@example.com") } }
        appointments.create(visit.copy(notes = "a".repeat(2000)), by = "admin@example.com")
    }

    @Test
    fun `refuses an appointment that overlaps another, but not one right before or after`() {
        // 8 h 30 to 10 h 00, UTC.
        appointments.create(visit.copy(durationMinutes = 90), by = "admin@example.com")

        listOf(monday, monday.minusSeconds(30 * 60), monday.plusSeconds(60 * 60)).forEach {
            assertThrows<AppointmentConflictException> {
                appointments.create(visit.copy(startsAt = it), by = "admin@example.com")
            }
        }
        assertThrows<AppointmentConflictException> {
            appointments.create(
                visit.copy(startsAt = monday.minusSeconds(60 * 60), durationMinutes = 180),
                by = "admin@example.com",
            )
        }
        appointments.create(visit.copy(startsAt = monday.minusSeconds(60 * 60)), by = "admin@example.com")
        appointments.create(visit.copy(startsAt = monday.plusSeconds(90 * 60)), by = "admin@example.com")
    }

    @Test
    fun `moves an appointment over its own slot, but not over another`() {
        val stored = appointments.create(visit, by = "admin@example.com")
        val other = appointments.create(visit.copy(startsAt = monday.plusSeconds(2 * 3600)), by = "admin@example.com")

        appointments.update(stored.id, visit.copy(startsAt = monday.plusSeconds(30 * 60)), by = "admin@example.com")
        assertThrows<AppointmentConflictException> {
            appointments.update(other.id, visit.copy(startsAt = monday.plusSeconds(3600)), by = "admin@example.com")
        }
    }

    @Test
    fun `changes an appointment`() {
        val stored = appointments.create(visit, by = "admin@example.com")

        val updated = appointments.update(stored.id, visit.copy(durationMinutes = 90), by = "admin@example.com")

        assertEquals(90, updated.fields.durationMinutes)
        assertEquals(listOf(updated), appointments.between(monday, monday.plusSeconds(1)))
    }

    @Test
    fun `deletes an appointment`() {
        val stored = appointments.create(visit, by = "admin@example.com")

        appointments.delete(stored.id, by = "admin@example.com")

        assertTrue(appointments.between(monday, monday.plusSeconds(1)).isEmpty())
    }

    @Test
    fun `tells when there is no such appointment, even over a slot already taken`() {
        assertThrows<UnknownAppointmentException> {
            appointments.update(UUID.randomUUID(), visit, by = "admin@example.com")
        }
        appointments.create(visit, by = "admin@example.com")
        assertThrows<UnknownAppointmentException> {
            appointments.update(UUID.randomUUID(), visit, by = "admin@example.com")
        }
        assertThrows<UnknownAppointmentException> { appointments.delete(UUID.randomUUID(), by = "admin@example.com") }
        assertEquals(1, history.changes.size)
    }

    @Test
    fun `keeps each change in the history, with the time before and after a move`() {
        val stored = appointments.create(visit, by = "admin@example.com")
        val moved = monday.plus(Duration.ofDays(1))
        appointments.update(
            stored.id,
            visit.copy(customerId = paulCustomer.id, startsAt = moved, durationMinutes = 90),
            by = "secretariat@example.com",
        )
        appointments.delete(stored.id, by = "admin@example.com")

        val before = AppointmentTime(monday, 60)
        val after = AppointmentTime(moved, 90)
        assertEquals(
            listOf(
                Change(
                    subject = ChangeSubject.APPOINTMENT,
                    recordId = stored.id,
                    customerId = camilleCustomer.id,
                    customerName = "Camille Durand",
                    action = ChangeAction.CREATE,
                    time = before,
                    by = "admin@example.com",
                ),
                Change(
                    subject = ChangeSubject.APPOINTMENT,
                    recordId = stored.id,
                    customerId = paulCustomer.id,
                    customerName = "Paul Lefèvre",
                    action = ChangeAction.UPDATE,
                    changedFields = setOf(ChangedField.CUSTOMER, ChangedField.STARTS_AT, ChangedField.DURATION_MINUTES),
                    time = after,
                    previousTime = before,
                    by = "secretariat@example.com",
                ),
                Change(
                    subject = ChangeSubject.APPOINTMENT,
                    recordId = stored.id,
                    customerId = paulCustomer.id,
                    customerName = "Paul Lefèvre",
                    action = ChangeAction.DELETE,
                    time = after,
                    by = "admin@example.com",
                ),
            ),
            history.changes,
        )
    }

    @Test
    fun `keeps the deletion of each appointment that goes with its customer`() {
        val first = appointments.create(visit, by = "admin@example.com")
        val second = appointments.create(visit.copy(startsAt = monday.plus(Duration.ofDays(7))), "admin@example.com")
        appointments.create(
            visit.copy(customerId = paulCustomer.id, startsAt = monday.plus(Duration.ofDays(1))),
            "a@b.fr",
        )

        changes.on(CustomerDeleting(camilleCustomer.id, by = "secretariat@example.com"))

        val deletions = history.changes.filter { it.action == ChangeAction.DELETE }
        assertEquals(setOf(first.id, second.id), deletions.map { it.recordId }.toSet())
        assertEquals(setOf("secretariat@example.com"), deletions.map { it.by }.toSet())
        assertEquals(setOf("Camille Durand"), deletions.map { it.customerName }.toSet())
    }

    @Test
    fun `keeps only the notes changed when the time stays`() {
        val stored = appointments.create(visit, by = "admin@example.com")

        appointments.update(stored.id, visit.copy(notes = "Sonner deux fois."), by = "admin@example.com")

        assertEquals(setOf(ChangedField.NOTES), history.changes.last().changedFields)
    }
}
