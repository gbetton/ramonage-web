package com.gbetton.ramonage.feature.phone

import com.gbetton.ramonage.feature.contacts.FakeGoogle
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.time.Duration

class FirebaseMessageSenderTest {
    private val google = FakeGoogle()
    private val properties =
        PhoneProperties("ramonage-betton-test", URI.create(google.url), timeout = Duration.ofSeconds(2))
    private val sender = FirebaseMessageSender("ramonage-betton-test", properties) { "ya29.access" }

    @AfterEach
    fun stopGoogle() {
        google.close()
    }

    @Test
    fun `sends the kind of request, and nothing else, to the phone`() {
        google.answer(PATH, """{"name": "projects/ramonage-betton-test/messages/1"}""")

        sender.send("phone-1", RequestKind.APPOINTMENT)

        val request = google.requests.single()
        assertEquals("POST", request.method)
        assertEquals("Bearer ya29.access", google.headers.single()["Authorization"])
        val expected =
            """
            {"message": {
                "fid": "phone-1",
                "data": {"kind": "appointment-request"},
                "android": {"priority": "HIGH", "ttl": "86400s"}
            }}
            """
        assertEquals(JsonMapper().readTree(expected), JsonMapper().readTree(request.body))
    }

    @Test
    fun `tells a phone that Firebase no longer knows from any other failure`() {
        google.answer(
            PATH,
            """{"error": {"code": 404, "status": "NOT_FOUND", "details": [{"errorCode": "UNREGISTERED"}]}}""",
            status = 404,
        )
        assertThrows<UnknownPhoneException> { sender.send("phone-1", RequestKind.CALLBACK) }

        google.answer(PATH, """{"error": {"code": 404, "status": "NOT_FOUND"}}""", status = 404)
        val failure = assertThrows<PhoneMessageException> { sender.send("phone-1", RequestKind.CALLBACK) }
        assertEquals("Firebase answered 404", failure.reason)
    }

    @Test
    fun `tells when Firebase is out of reach`() {
        google.close()

        val failure = assertThrows<PhoneMessageException> { sender.send("phone-1", RequestKind.CALLBACK) }
        assertEquals("Firebase out of reach", failure.reason)
    }

    @Test
    fun `only logs without a Firebase project`() {
        assertInstanceOf(FirebaseMessageSender::class.java, PhoneConfig().phoneMessageSender(properties))
        for (none in listOf(null, " ")) {
            val only = PhoneConfig().phoneMessageSender(properties.copy(firebaseProject = none))
            assertInstanceOf(LoggingMessageSender::class.java, only)
            only.send("phone-1", RequestKind.CALLBACK)
        }
        assertEquals(0, google.requests.size)
    }

    private companion object {
        const val PATH = "/v1/projects/ramonage-betton-test/messages:send"
    }
}
