package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.feature.appointment.AppointmentBook
import com.gbetton.ramonage.feature.appointment.AppointmentConflictException
import com.gbetton.ramonage.feature.appointment.AppointmentInput
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.customer.JdbcCustomerStore
import com.gbetton.ramonage.feature.customer.anotherPhone
import com.gbetton.ramonage.feature.customer.camilleFields
import com.gbetton.ramonage.feature.services.ServiceKind
import com.ninjasquad.springmockk.MockkBean
import io.mockk.clearMocks
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.simple.JdbcClient
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** With the real agenda and database. Skipped on machines without Docker; CI always runs it. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class RequestAnswersTest(
    @Autowired private val answers: RequestAnswers,
    @Autowired private val requests: AppointmentRequestStore,
    @Autowired private val appointments: AppointmentBook,
    @Autowired private val customers: JdbcCustomerStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    // Nothing runs in the background: the emails stay in the queue.
    @MockkBean(relaxed = true)
    private lateinit var dispatcher: BackgroundDispatcher

    private val first = Instant.parse("2027-01-14T08:00:00Z")
    private val second = Instant.parse("2027-01-15T08:00:00Z")
    private val request = AppointmentRequest(ServiceKind.entries.toSet(), listOf(first, second), "Sonnez au portail.")
    private lateinit var customerId: UUID

    @BeforeEach
    fun oneRequest() {
        jdbcClient.sql("DELETE FROM customer").update()
        customerId = customers.insert(camilleFields, by = ADMIN).id
        requests.insert(customerId, request)
        answers.clock = Clock.fixed(first.minusSeconds(1), ZoneOffset.UTC)
        // The emails left waiting are also sent when the application starts.
        clearMocks(dispatcher)
    }

    private fun waitingId() = requests.findWaiting().single().id

    private fun state() = requests.findLatest(customerId)?.state

    private fun queued() = jdbcClient.sql("SELECT kind FROM email_queue").query(String::class.java).list()

    private fun booked() = appointments.ofCustomer(customerId)

    @Test
    fun `accepts a slot as an appointment, with the services and the message, and closes the request`() {
        val id = waitingId()

        val appointment = answers.accept(id, second, ADMIN)

        assertEquals(listOf(appointment), booked())
        with(appointment.fields) {
            assertEquals(second, startsAt)
            // 1 hour for the sweeping and 2 hours for the roof.
            assertEquals(180, durationMinutes)
            assertEquals(request.services, services)
            assertEquals("Sonnez au portail.", notes)
        }
        assertEquals(RequestState.ACCEPTED, state())
        assertEquals(listOf(RequestAcceptedEmail.KIND), queued())
        assertEquals(appointment.id, requests.findAcceptedAppointment(customerId))
        verify(exactly = 1) { dispatcher.dispatch(BackgroundWork.EMAILS) }
        assertEquals(
            listOf(ADMIN, appointment.id),
            jdbcClient
                .sql("SELECT answered_by, appointment_id FROM appointment_request WHERE answered_at IS NOT NULL")
                .query { rs, _ -> listOf(rs.getString(1), rs.getObject(2)) }
                .single(),
        )
    }

    @Test
    fun `keeps an accepted request when its appointment is deleted`() {
        val appointment = answers.accept(waitingId(), first, ADMIN)

        appointments.delete(appointment.id, ADMIN)

        assertEquals(RequestState.ACCEPTED, state())
        assertNull(requests.findAcceptedAppointment(customerId))
    }

    @Test
    fun `changes nothing when the slot is taken, started or not asked for`() {
        val id = waitingId()
        val other =
            customers
                .insert(
                    camilleFields.copy(lastName = "Martin", phone = anotherPhone(), email = null),
                    by = ADMIN,
                ).id
        // Only over the last half hour of the slot.
        appointments.create(AppointmentInput(other, second.plusSeconds(9000), 60, null), ADMIN)

        assertThrows<AppointmentConflictException> { answers.accept(id, second, ADMIN) }
        assertThrows<SlotNotAskedException> { answers.accept(id, first.plusSeconds(1800), ADMIN) }
        answers.clock = Clock.fixed(first, ZoneOffset.UTC)
        assertThrows<SlotStartedException> { answers.accept(id, first, ADMIN) }

        assertEquals(RequestState.WAITING, state())
        assertEquals(emptyList<Any>(), booked() + queued())
    }

    @Test
    fun `refuses a request without any appointment, and the customer can send another at once`() {
        val id = waitingId()

        answers.refuse(id, ADMIN)

        assertEquals(RequestState.REFUSED, state())
        assertEquals(emptyList<Any>(), booked())
        assertThrows<RequestNotWaitingException> { answers.refuse(id, ADMIN) }
        assertEquals(listOf(RequestRefusedEmail.KIND), queued())
        assertThrows<RequestNotWaitingException> { answers.accept(id, first, ADMIN) }
        assertTrue(requests.insert(customerId, request))
        assertEquals(RequestState.WAITING, state())
    }

    @Test
    fun `answers neither an unknown request nor one that no longer waits`() {
        val id = waitingId()
        requests.cancel(customerId)

        assertThrows<UnknownRequestException> { answers.accept(UUID.randomUUID(), first, ADMIN) }
        assertThrows<RequestNotWaitingException> { answers.accept(id, first, ADMIN) }
        assertThrows<UnknownRequestException> { answers.refuse(UUID.randomUUID(), ADMIN) }
        assertThrows<RequestNotWaitingException> { answers.refuse(id, ADMIN) }

        assertEquals(RequestState.CANCELLED, state())
        assertEquals(emptyList<Any>(), booked())
    }

    @Test
    fun `makes a single appointment when several administrators accept at once, on different slots`() {
        val id = waitingId()
        val accepted =
            Executors.newFixedThreadPool(4).use { pool ->
                pool
                    .invokeAll(
                        List(4) { index ->
                            Callable {
                                runCatching { answers.accept(id, request.slots[index % 2], ADMIN) }
                            }
                        },
                    ).map { it.get() }
            }

        assertEquals(1, accepted.count { it.isSuccess })
        assertEquals(
            setOf<Any?>(RequestNotWaitingException::class),
            accepted.mapNotNull { it.exceptionOrNull() }.map { it::class }.toSet(),
        )
        assertEquals(1, booked().size)
        assertEquals(1, queued().size)
    }

    companion object {
        private const val ADMIN = "admin@example.com"

        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
