package com.gbetton.ramonage.feature.appointmentemail

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.feature.appointment.AppointmentBook
import com.gbetton.ramonage.feature.appointment.AppointmentInput
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerInput
import com.gbetton.ramonage.feature.email.EmailMessage
import com.gbetton.ramonage.feature.email.EmailQueue
import com.gbetton.ramonage.feature.email.EmailSender
import com.gbetton.ramonage.feature.email.EmailsLeftException
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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
import java.time.Duration
import java.time.Instant
import java.util.UUID

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class AppointmentEmailsSendingTest(
    @Autowired private val appointments: AppointmentBook,
    @Autowired private val customers: CustomerBook,
    @Autowired private val emails: EmailQueue,
    @Autowired private val jdbcClient: JdbcClient,
) {
    @MockkBean
    private lateinit var sender: EmailSender

    // Nothing runs the queue meanwhile: each test does.
    @Suppress("UnusedPrivateProperty")
    @MockkBean(relaxed = true)
    private lateinit var dispatcher: BackgroundDispatcher

    private val sent = mutableListOf<EmailMessage>()

    // Far enough to stay upcoming, whenever the test runs.
    private val visit = Instant.parse("2099-01-19T09:00:00Z")
    private val admin = "admin@example.com"

    @BeforeEach
    fun startEmpty() {
        jdbcClient.sql("DELETE FROM customer").update()
        every { sender.send(any()) } answers { sent += firstArg<EmailMessage>() }
    }

    private fun camille(): UUID =
        customers
            .create(
                CustomerInput(
                    firstName = "Camille",
                    lastName = "Durand",
                    phone = "06 39 98 45 67",
                    email = "camille@example.com",
                    address = "Annecy",
                    notes = null,
                    inserts = emptySet(),
                    fluePipe = false,
                    heatingSystems = emptySet(),
                ),
                Author.Admin(admin),
            ).id

    @Test
    fun `sends one email for each move, then one for the deletion, each with its own dates`() {
        val input = AppointmentInput(camille(), visit, durationMinutes = 60, notes = "Un chien méchant")
        val id = appointments.create(input, admin).id
        appointments.update(id, input.copy(startsAt = visit.plus(Duration.ofDays(1))), admin)
        appointments.update(id, input.copy(startsAt = visit.plus(Duration.ofDays(2))), admin)
        appointments.delete(id, admin)

        emails.run()
        emails.run()

        assertEquals(
            listOf(
                "Rendez-vous déplacé : mardi 20 janvier à 10 h",
                "Rendez-vous déplacé : mercredi 21 janvier à 10 h",
                "Rendez-vous annulé : mercredi 21 janvier à 10 h",
            ),
            sent.map { it.subject },
        )
        assertFalse(sent.any { "chien" in it.text })
    }

    @Test
    fun `sends nothing about the appointments deleted with their customer`() {
        val customer = camille()
        appointments.create(AppointmentInput(customer, visit, durationMinutes = 60, notes = null), admin)

        customers.delete(customer, Author.Admin(admin))
        emails.run()

        assertEquals(emptyList<EmailMessage>(), sent)
    }

    @Test
    fun `keeps the appointment as changed when the email cannot be sent`() {
        val input = AppointmentInput(camille(), visit, durationMinutes = 60, notes = null)
        val id = appointments.create(input, admin).id
        every { sender.send(any()) } throws IllegalStateException()

        val later = visit.plus(Duration.ofDays(1))
        appointments.update(id, input.copy(startsAt = later), admin)
        assertThrows<EmailsLeftException> { emails.run() }

        assertEquals(listOf(later), appointments.ofCustomer(input.customerId).map { it.fields.startsAt })
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
