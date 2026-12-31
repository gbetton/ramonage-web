package com.gbetton.ramonage.feature.email

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.contacts.SyncFailure
import com.gbetton.ramonage.feature.contacts.SyncFailureReason
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerInput
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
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
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.transaction.support.TransactionTemplate
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.util.UUID

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@ExtendWith(OutputCaptureExtension::class)
@Import(EmailQueueTest.Writers::class)
class EmailQueueTest(
    @Autowired private val emails: EmailQueue,
    @Autowired private val store: EmailQueueStore,
    @Autowired private val customers: CustomerBook,
    @Autowired private val transactions: TransactionTemplate,
    @Autowired private val jdbcClient: JdbcClient,
) {
    @MockkBean
    private lateinit var sender: EmailSender

    // Nothing runs the queue meanwhile: each test does.
    @MockkBean(relaxed = true)
    private lateinit var dispatcher: BackgroundDispatcher

    /** Writes to the customer at the address of the record, if any. */
    @TestConfiguration
    class Writers {
        @Bean
        fun welcome(customers: CustomerBook) =
            object : EmailWriter {
                override val kind = "welcome"

                override fun write(
                    customerId: UUID,
                    changeId: Long?,
                ): EmailMessage? =
                    customers.list().single { it.id == customerId }.fields.email?.let {
                        EmailMessage(it, "Bienvenue", "Un texte secret")
                    }
            }
    }

    private val sent = mutableListOf<String>()

    @BeforeEach
    fun startEmpty() {
        jdbcClient.sql("DELETE FROM customer").update()
        every { sender.send(any()) } answers { sent += firstArg<EmailMessage>().to }
    }

    private fun customer(
        email: String?,
        phone: String = "06 39 98 45 67",
    ): UUID =
        customers
            .create(
                CustomerInput(
                    firstName = "Camille",
                    lastName = "Durand",
                    phone = phone,
                    email = email,
                    address = "Annecy",
                    notes = null,
                    inserts = emptySet(),
                    fluePipe = false,
                    heatingSystems = emptySet(),
                ),
                Author.Admin("admin@example.com"),
            ).id

    @Test
    fun `sends in the background once the change is committed, and only once`() {
        val camille = customer("camille@example.com")
        transactions.execute {
            emails.add("welcome", camille)
            verify(exactly = 0) { dispatcher.dispatch(BackgroundWork.EMAILS) }
        }
        verify(exactly = 1) { dispatcher.dispatch(BackgroundWork.EMAILS) }
        assertEquals(emptyList<String>(), sent)

        emails.run()
        emails.run()

        assertEquals(listOf("camille@example.com"), sent)
    }

    @Test
    fun `sends nothing for a change rolled back, a customer deleted, or an email with nothing to say`() {
        val camille = customer("camille@example.com")
        transactions.execute {
            emails.add("welcome", camille)
            it.setRollbackOnly()
        }
        emails.add("welcome", camille)
        customers.delete(camille, Author.Admin("admin@example.com"))
        emails.add("welcome", customer(email = null))

        emails.run()

        assertEquals(emptyList<String>(), sent)
        assertEquals(emptyList<QueuedEmail>(), store.waiting())
    }

    @Test
    fun `tries a failed email ten times, without holding back the others, and never logs whom it is for`(
        output: CapturedOutput,
    ) {
        every { sender.send(match { it.to == "camille@example.com" }) } throws
            SyncFailure(SyncFailureReason.GOOGLE_UNAVAILABLE)
        emails.add("welcome", customer("camille@example.com"))
        emails.add("welcome", customer("paul@example.com", phone = "06 39 98 45 68"))

        repeat(9) { assertThrows<EmailsLeftException> { emails.run() } }
        assertEquals(1, store.waiting().size)
        emails.run()

        assertEquals(emptyList<QueuedEmail>(), store.waiting())
        assertEquals(listOf("paul@example.com"), sent)
        assertTrue(output.all.contains("(welcome) given up after 10 attempts: google-unavailable"))
        assertFalse(output.all.contains("camille@example.com"))
        assertFalse(output.all.contains("Un texte secret"))
    }

    @Test
    fun `gives up a kind that nobody writes`() {
        emails.add("unknown", customer("camille@example.com"))

        repeat(9) { assertThrows<EmailsLeftException> { emails.run() } }
        emails.run()

        assertEquals(emptyList<QueuedEmail>(), store.waiting())
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
