package com.gbetton.ramonage.feature.phone

import com.gbetton.ramonage.feature.appointmentrequest.AppointmentRequested
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.callback.CallbackRequest
import com.gbetton.ramonage.feature.callback.CallbackRequests
import com.gbetton.ramonage.feature.services.ServiceKind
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
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.ApplicationEventPublisher
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.transaction.support.TransactionTemplate
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@ExtendWith(OutputCaptureExtension::class)
class PhoneMessagesTest(
    @Autowired private val messages: PhoneMessages,
    @Autowired private val phones: PhoneStore,
    @Autowired private val callbacks: CallbackRequests,
    @Autowired private val events: ApplicationEventPublisher,
    @Autowired private val transactions: TransactionTemplate,
    @Autowired private val jdbcClient: JdbcClient,
) {
    @MockkBean
    private lateinit var sender: PhoneMessageSender

    // Nothing runs the queue meanwhile: each test does.
    @MockkBean(relaxed = true)
    private lateinit var dispatcher: BackgroundDispatcher

    private val sent = mutableListOf<Pair<String, RequestKind>>()
    private val camille =
        CallbackRequest(setOf(ServiceKind.ROOF_CLEANING), emptySet(), "Durand", "Camille", "06 39 98 45 67", "Annecy")

    @BeforeEach
    fun startEmpty() {
        listOf("admin_phone", "admin", "callback_request").forEach { jdbcClient.sql("DELETE FROM $it").update() }
        every { sender.send(any(), any()) } answers { sent += firstArg<String>() to secondArg<RequestKind>() }
    }

    @Test
    fun `tells every phone once of each new request, in the background once it is stored`() {
        jdbcClient.sql("INSERT INTO admin (email, added_by) VALUES ('alex@example.com', 'admin@example.com')").update()
        repeat(2) { phones.register("phone-1", "admin@example.com") }
        phones.register("phone-2", "alex@example.com")

        transactions.execute {
            callbacks.send(camille)
            verify(exactly = 0) { dispatcher.dispatch(BackgroundWork.PHONE_MESSAGES) }
        }
        verify(exactly = 1) { dispatcher.dispatch(BackgroundWork.PHONE_MESSAGES) }
        assertEquals(emptyList<Pair<String, RequestKind>>(), sent)
        messages.run()
        messages.run()
        assertEquals(listOf("phone-1" to RequestKind.CALLBACK, "phone-2" to RequestKind.CALLBACK), sent)

        sent.clear()
        events.publishEvent(AppointmentRequested)
        messages.run()
        assertEquals(listOf("phone-1" to RequestKind.APPOINTMENT, "phone-2" to RequestKind.APPOINTMENT), sent)
    }

    @Test
    fun `has nothing to do for a request rolled back, or without a phone`() {
        callbacks.send(camille)
        assertEquals(1, count("callback_request"))

        phones.register("phone-1", "admin@example.com")
        transactions.execute {
            callbacks.send(camille)
            it.setRollbackOnly()
        }

        verify(exactly = 0) { dispatcher.dispatch(BackgroundWork.PHONE_MESSAGES) }
        assertEquals(0, count("phone_message_queue"))
    }

    @Test
    fun `tells nothing to a phone removed meanwhile, nor to the one of an account without access`() {
        phones.register("phone-1", "admin@example.com")
        // As the previous primary administrator, once the configuration names another.
        phones.register("phone-2", "previous@example.com")
        callbacks.send(camille)
        phones.remove("phone-1", "admin@example.com")

        messages.run()

        assertEquals(emptyList<Pair<String, RequestKind>>(), sent)
        assertEquals(0, count("admin_phone"))
    }

    @Test
    fun `removes a phone that Firebase no longer knows, with all its messages`() {
        every { sender.send("phone-1", any()) } throws UnknownPhoneException(IllegalStateException())
        phones.register("phone-1", "admin@example.com")
        phones.register("phone-2", "admin@example.com")
        callbacks.send(camille)

        messages.run()

        assertEquals(listOf("phone-2" to RequestKind.CALLBACK), sent)
        assertEquals(1, count("admin_phone"))
        assertEquals(0, count("phone_message_queue"))
    }

    @Test
    fun `keeps the request, tries only the failed phone ten times, and never logs which one`(output: CapturedOutput) {
        every { sender.send("phone-1", any()) } throws
            PhoneMessageException("Firebase answered 503", IllegalStateException("phone-1"))
        phones.register("phone-1", "admin@example.com")
        phones.register("phone-2", "admin@example.com")
        callbacks.send(camille)

        repeat(9) { assertThrows<PhoneMessagesLeftException> { messages.run() } }
        assertEquals(1, count("phone_message_queue"))
        messages.run()

        assertEquals(0, count("phone_message_queue"))
        assertEquals(listOf("phone-2" to RequestKind.CALLBACK), sent)
        assertEquals(1, count("callback_request"))
        assertEquals(2, count("admin_phone"))
        assertTrue(output.all.contains("given up after 10 attempts: Firebase answered 503"))
        assertFalse(output.all.contains("phone-1"))
    }

    @Test
    fun `tries again after a failure that is not from Firebase`() {
        every { sender.send(any(), any()) } throws IllegalStateException("no credentials")
        phones.register("phone-1", "admin@example.com")
        callbacks.send(camille)

        assertThrows<PhoneMessagesLeftException> { messages.run() }
        assertEquals(1, count("phone_message_queue"))
    }

    private fun count(table: String): Int =
        jdbcClient.sql("SELECT count(*) FROM $table").query(Int::class.java).single()

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
