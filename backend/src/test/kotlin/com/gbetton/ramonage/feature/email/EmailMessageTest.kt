package com.gbetton.ramonage.feature.email

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.Base64

class EmailMessageTest {
    private val email =
        EmailMessage(
            to = "camille@example.com",
            subject = "Créez votre mot de passe pour suivre vos rendez-vous de ramonage 🏠",
            text = "Bonjour,\n\nÀ bientôt.\n".repeat(20),
        )

    /** The headers, unfolded, then the body. */
    private fun parsed(mime: String): Pair<Map<String, String>, String> {
        val (head, body) = mime.split("\r\n\r\n", limit = 2)
        val headers =
            head.replace("\r\n ", " ").split("\r\n").associate {
                it.substringBefore(": ") to
                    it.substringAfter(": ")
            }
        return headers to body
    }

    @Test
    fun `writes an email that keeps the accents, in lines of ASCII short enough`() {
        val mime = email.toMime("contact@example.com")

        val (headers, body) = parsed(mime)
        assertEquals("contact@example.com", headers["From"])
        assertEquals("camille@example.com", headers["To"])
        assertEquals("text/plain; charset=UTF-8", headers["Content-Type"])
        val subject =
            headers.getValue("Subject").split(" ").joinToString("") {
                String(Base64.getDecoder().decode(it.removeSurrounding("=?UTF-8?B?", "?=")))
            }
        assertEquals(email.subject, subject)
        assertEquals(email.text, String(Base64.getMimeDecoder().decode(body)))
        assertTrue(mime.all { it.code < 128 })
        assertTrue(mime.split("\r\n").all { it.length <= 78 })
    }

    @Test
    fun `lets no text of the subject become a header`() {
        val mime = email.copy(subject = "Bonjour\r\nBcc: other@example.com").toMime("contact@example.com")

        assertFalse(mime.contains("Bcc"))
    }

    @Test
    fun `refuses what is not one address, without telling it`() {
        listOf(
            "camille",
            "camille@example.com, other@example.com",
            "camille@example.com\r\nBcc: other@example.com",
            "camille@example.com\r\n",
        ).forEach { address ->
            val error = assertThrows<IllegalArgumentException> { email.copy(to = address) }
            assertEquals("Not a valid address", error.message)
        }
    }
}
