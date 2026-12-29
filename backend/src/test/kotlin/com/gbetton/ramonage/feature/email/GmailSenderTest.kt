package com.gbetton.ramonage.feature.email

import com.gbetton.ramonage.feature.admin.AdminDirectory
import com.gbetton.ramonage.feature.contacts.FakeGoogle
import com.gbetton.ramonage.feature.contacts.GoogleAccessTokens
import com.gbetton.ramonage.feature.contacts.SyncFailure
import com.gbetton.ramonage.feature.contacts.SyncFailureReason
import com.gbetton.ramonage.feature.instance.InstanceId
import com.gbetton.ramonage.feature.instance.InstanceProperties
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.net.URI
import java.time.Duration
import java.util.Base64

class GmailSenderTest {
    private val google = FakeGoogle()
    private val tokens =
        mockk<GoogleAccessTokens>(relaxUnitFun = true) {
            every { currentForEmail() } returns
                "ya29.access"
        }
    private val admins =
        mockk<AdminDirectory> {
            every { isAdmin(any()) } returns false
            every { isAdmin("admin@example.com") } returns true
        }
    private val path = "/gmail/v1/users/me/messages/send"

    private fun properties(
        send: Boolean = true,
        siteUrl: URI? = URI.create("https://ramonage.example.com"),
    ) = EmailProperties("contact@example.com", send, URI.create(google.url), Duration.ofSeconds(2), siteUrl)

    private fun instance(id: InstanceId) = InstanceProperties(id, "admin@example.com")

    private fun sender(
        id: InstanceId,
        send: Boolean = true,
    ) = EmailConfig().emailSender(properties(send), instance(id), tokens, admins)

    private fun emailTo(address: String) = EmailMessage(address, "Bonjour", "À bientôt")

    @AfterEach
    fun stopGoogle() {
        google.close()
    }

    @Test
    fun `sends the email from the address of the configuration`() {
        google.answer(path, """{"id": "1"}""")

        sender(InstanceId.PRODUCTION).send(emailTo("camille@example.com"))

        val request = google.requests.single()
        assertEquals("POST", request.method)
        assertEquals("Bearer ya29.access", google.headers.single()["Authorization"])
        val raw = checkNotNull(Regex("""^\{"raw":"([A-Za-z0-9_=-]+)"}$""").find(request.body)).groupValues[1]
        val mime = String(Base64.getUrlDecoder().decode(raw))
        assertTrue(mime.startsWith("From: contact@example.com\r\nTo: camille@example.com\r\n"), mime)
    }

    @Test
    fun `refuses to send emails without the address of the site, for their links`() {
        val forgotten = properties(siteUrl = null)

        assertThrows<IllegalStateException> {
            EmailConfig().emailSender(forgotten, instance(InstanceId.TEST), tokens, admins)
        }
        assertEquals(URI.create("http://localhost:5173/page"), forgotten.linkTo("/page"))
    }

    @Test
    fun `refuses to send emails whose links are not in HTTPS on the production instance`() {
        val local = properties(siteUrl = URI.create("http://localhost:5173"))

        assertThrows<IllegalStateException> {
            EmailConfig().emailSender(local, instance(InstanceId.PRODUCTION), tokens, admins)
        }
    }

    @Test
    fun `sends the emails of a developer who asks for it, with links to their front end`() {
        val local = properties(siteUrl = URI.create("http://localhost:5174"))

        assertInstanceOf(
            GmailSender::class.java,
            EmailConfig().emailSender(local, instance(InstanceId.TEST), tokens, admins),
        )
        assertEquals(URI.create("http://localhost:5174/page"), local.linkTo("/page"))
    }

    @Test
    fun `only writes to the administrators outside production`() {
        google.answer(path, """{"id": "1"}""")
        val sender = sender(InstanceId.TEST)

        sender.send(emailTo("camille@example.com"))
        assertEquals(0, google.requests.size)

        sender.send(emailTo("admin@example.com"))
        assertEquals(1, google.requests.size)
    }

    @Test
    fun `tells why Google did not send, and asks for a new token once refused`() {
        google.answer(path, """{"error": {"code": 401}}""", status = 401)

        val failure = assertThrows<SyncFailure> { sender(InstanceId.PRODUCTION).send(emailTo("camille@example.com")) }

        assertEquals(SyncFailureReason.ACCESS_REVOKED, failure.reason)
        verify { tokens.forget() }
    }

    @Test
    fun `only logs the emails unless told to send them, which production must be`() {
        assertInstanceOf(LoggingSender::class.java, sender(InstanceId.TEST, send = false))
        assertThrows<IllegalStateException> { sender(InstanceId.PRODUCTION, send = false) }
    }
}
