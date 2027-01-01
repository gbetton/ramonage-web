package com.gbetton.ramonage.feature.alert

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.feature.auth.AttemptsRepeated
import com.gbetton.ramonage.feature.auth.LimitedAttempt
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerInput
import com.gbetton.ramonage.feature.email.EmailMessage
import com.gbetton.ramonage.feature.email.EmailSender
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.ApplicationEventPublisher
import org.springframework.jdbc.core.simple.JdbcClient
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.util.UUID

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@ExtendWith(OutputCaptureExtension::class)
class AttemptAlertsTest(
    @Autowired private val alerts: AttemptAlerts,
    @Autowired private val cleaning: AttemptAlertCleaning,
    @Autowired private val customers: CustomerBook,
    @Autowired private val events: ApplicationEventPublisher,
    @Autowired private val jdbcClient: JdbcClient,
) {
    @MockkBean
    private lateinit var sender: EmailSender

    // Nothing runs the queue meanwhile: each test does.
    @MockkBean(relaxed = true)
    private lateinit var dispatcher: BackgroundDispatcher

    private val sent = mutableListOf<EmailMessage>()

    @BeforeEach
    fun startEmpty() {
        listOf("attempt_alert", "admin", "customer").forEach { jdbcClient.sql("DELETE FROM $it").update() }
        alerts.answers.forget(AttemptAlerts.ALL_CLIENTS)
        every { sender.send(any()) } answers { sent += firstArg<EmailMessage>() }
    }

    private fun repeated(
        client: String = "203.0.113.24",
        attempt: LimitedAttempt = LimitedAttempt.CUSTOMER_SIGN_IN,
        customerId: UUID? = null,
    ) = events.publishEvent(AttemptsRepeated(attempt, client, customerId))

    private fun addAdmin() {
        jdbcClient.sql("INSERT INTO admin (email, added_by) VALUES ('alex@example.com', 'admin@example.com')").update()
    }

    @Test
    fun `tells each administrator once of the attempts, the time, the address and the customer`() {
        addAdmin()
        val hugo = customers.create(HUGO, by = Author.Admin("admin@example.com")).id

        repeat(2) { repeated(attempt = LimitedAttempt.PHONE_CHANGE, customerId = hugo) }
        jdbcClient.sql("UPDATE attempt_alert SET attempted_at = '2026-12-31T13:32:00Z'").update()
        verify(exactly = 1) { dispatcher.dispatch(BackgroundWork.ATTEMPT_ALERTS) }
        repeat(2) { alerts.run() }

        assertEquals(setOf("admin@example.com", "alex@example.com"), sent.map { it.to }.toSet())
        assertEquals(2, sent.size)
        assertEquals("Tentatives répétées depuis une même adresse IP", sent.first().subject)
        assertEquals(
            """
            Bonjour,

            Quelqu'un essaie de nombreuses fois de changer de numéro de téléphone dans l'espace client.

            Quand : jeudi 31 décembre 2026 à 14 h 32
            Adresse IP : 203.0.113.24
            Client connecté : Hugo Arnaud
            http://localhost:5173/clients/$hugo

            Les tentatives au-delà de la limite sont refusées. Vous ne recevrez pas d'autre message sur ces tentatives depuis cette adresse IP avant demain.

            """.trimIndent(),
            sent.first().text,
        )
    }

    @Test
    fun `has a text for each kind of attempt, and says when nobody is signed in`() {
        LimitedAttempt.entries.forEach { repeated(attempt = it) }

        alerts.run()

        assertEquals(LimitedAttempt.entries.size, sent.map { it.text }.toSet().size)
        assertTrue(sent.all { "Client connecté : aucun\n" in it.text })
    }

    @Test
    fun `tells of a customer deleted meanwhile without them`() {
        repeated(customerId = UUID.randomUUID())

        alerts.run()

        assertTrue("Client connecté : aucun\n" in sent.single().text)
    }

    @Test
    fun `tells again a day later, and keeps the address no longer`() {
        repeated()
        jdbcClient.sql("UPDATE attempt_alert SET attempted_at = now() - INTERVAL '25 hours'").update()
        repeated()
        repeated()
        assertEquals(2, count("attempt_alert"))

        cleaning.run()

        assertEquals(1, count("attempt_alert"))
    }

    @Test
    fun `stops at a number of alerts a day, when the attack comes from many addresses`() {
        repeat(AttemptAlerts.MAX_A_DAY + 5) { repeated(client = "203.0.113.$it") }

        assertEquals(AttemptAlerts.MAX_A_DAY, count("attempt_alert"))

        // Not even asked any more: there would be room for it.
        jdbcClient.sql("DELETE FROM attempt_alert").update()
        repeated()
        assertEquals(0, count("attempt_alert"))
    }

    @Test
    fun `still tells of the attempts after many failures of the database`() {
        val queue = mockk<AttemptAlertStore>()
        val alerts = AttemptAlerts(queue, mockk(relaxed = true), mockk(), sender, dispatcher)
        val repeated = AttemptsRepeated(LimitedAttempt.CUSTOMER_SIGN_IN, "203.0.113.24", null)
        every { queue.add(any(), any(), any()) } throws IllegalStateException("The database is down")
        repeat(AttemptAlerts.MAX_A_DAY) { assertThrows<IllegalStateException> { alerts.onAttemptsRepeated(repeated) } }

        every { queue.add(any(), any(), any()) } returns true
        alerts.onAttemptsRepeated(repeated)

        verify(exactly = 1) { dispatcher.dispatch(BackgroundWork.ATTEMPT_ALERTS) }
    }

    @Test
    fun `tells nothing to an administrator removed meanwhile`() {
        addAdmin()
        repeated()
        jdbcClient.sql("DELETE FROM admin").update()

        alerts.run()

        assertEquals(listOf("admin@example.com"), sent.map { it.to })
        assertEquals(0, count("attempt_alert_email"))
    }

    @Test
    fun `tries only the failed email ten times, and never logs the addresses`(output: CapturedOutput) {
        addAdmin()
        every { sender.send(match { it.to == "alex@example.com" }) } throws IllegalStateException("alex@example.com")
        repeated()

        repeat(9) { assertThrows<AlertsLeftException> { alerts.run() } }
        assertEquals(1, count("attempt_alert_email"))
        alerts.run()

        assertEquals(0, count("attempt_alert_email"))
        assertEquals(listOf("admin@example.com"), sent.map { it.to })
        assertTrue(output.all.contains("given up after 10 attempts: IllegalStateException"))
        assertFalse(output.all.contains("alex@example.com"))
        assertFalse(output.all.contains("203.0.113.24"))
    }

    private fun count(table: String): Int =
        jdbcClient.sql("SELECT count(*) FROM $table").query(Int::class.java).single()

    companion object {
        private val HUGO =
            CustomerInput(
                firstName = "Hugo",
                lastName = "Arnaud",
                phone = "06 39 98 45 67",
                email = null,
                address = "Annecy",
                notes = null,
                inserts = emptySet(),
                fluePipe = false,
                heatingSystems = emptySet(),
            )

        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
