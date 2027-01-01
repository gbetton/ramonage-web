package com.gbetton.ramonage.feature.email

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.net.URI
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
        val mime = email.toMime("contact@example.com", SITE)

        val (headers, body) = parsed(mime)
        assertEquals("contact@example.com", headers["From"])
        assertEquals("camille@example.com", headers["To"])
        assertEquals("multipart/alternative; boundary=\"=_ramonage\"", headers["Content-Type"])
        val subject =
            headers.getValue("Subject").split(" ").joinToString("") {
                String(Base64.getDecoder().decode(it.removeSurrounding("=?UTF-8?B?", "?=")))
            }
        assertEquals(email.subject, subject)
        assertEquals(email.text, parts(body).getValue("text/plain; charset=UTF-8"))
        assertTrue(mime.all { it.code < 128 })
        assertTrue(mime.split("\r\n").all { it.length <= 78 })
    }

    /** The content of each part, by its type. */
    private fun parts(body: String): Map<String, String> {
        val parts = body.split("--=_ramonage")
        assertEquals("--\r\n", parts.last())
        return parts.drop(1).dropLast(1).associate {
            val (headers, content) = parsed(it.removePrefix("\r\n"))
            headers.getValue("Content-Type") to String(Base64.getMimeDecoder().decode(content))
        }
    }

    @Test
    fun `also writes the text in HTML, with its lines and its links, and nothing typed taken for HTML`() {
        val long = "Une phrase bien plus longue que les 78 caractères auxquels Gmail coupe les lignes d'un texte brut."
        val mime =
            email
                .copy(text = "Bonjour <b>Hugo</b> & Léa,\n\n$long\nhttps://example.com/a?b=1&c=2#jeton\n")
                .toMime("contact@example.com", SITE)

        assertEquals(
            """
            <!DOCTYPE html>
            <html lang="fr"><body>
            Bonjour &lt;b&gt;Hugo&lt;/b&gt; &amp; Léa,<br>
            <br>
            ${long.replace("'", "&#39;")}<br>
            <a href="https://example.com/a?b=1&amp;c=2#jeton">https://example.com/a?b=1&amp;c=2#jeton</a>
            </body></html>

            """.trimIndent(),
            parts(parsed(mime).second).getValue("text/html; charset=UTF-8"),
        )
    }

    @Test
    fun `makes a link of the addresses of the site only, without what follows them`() {
        val text =
            listOf(
                "https://other.example/a",
                "https://example.com.other.example/a",
                "http://example.com/a",
                "<https://example.com/a>",
            ).joinToString("\n")
        val mime = email.copy(text = text).toMime("contact@example.com", SITE)

        assertEquals(
            """
            <!DOCTYPE html>
            <html lang="fr"><body>
            https://other.example/a<br>
            https://example.com.other.example/a<br>
            http://example.com/a<br>
            &lt;<a href="https://example.com/a">https://example.com/a</a>&gt;
            </body></html>

            """.trimIndent(),
            parts(parsed(mime).second).getValue("text/html; charset=UTF-8"),
        )
    }

    @Test
    fun `lets no text of the subject become a header`() {
        val mime = email.copy(subject = "Bonjour\r\nBcc: other@example.com").toMime("contact@example.com", SITE)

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

    private companion object {
        val SITE: URI = URI.create("https://example.com")
    }
}
