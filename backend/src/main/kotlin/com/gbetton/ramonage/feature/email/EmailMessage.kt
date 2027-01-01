package com.gbetton.ramonage.feature.email

import com.gbetton.ramonage.common.EmailAddress
import com.gbetton.ramonage.feature.contacts.SyncFailure
import org.springframework.web.util.HtmlUtils
import java.net.URI
import java.util.Base64
import java.util.UUID

/** An email to one person: a text, without any layout. */
data class EmailMessage(
    val to: String,
    val subject: String,
    val text: String,
) {
    init {
        // Also keeps a second address or a header out of it; isValid() alone ignores a line break at the end.
        // The address is not in the message, which may be logged.
        require(EmailAddress.isValid(to) && to == to.trim()) { "Not a valid address" }
    }

    /**
     * The email as it goes over the Internet (RFC 5322), in ASCII: the subject and the text are encoded. The text
     * goes twice, plain and in HTML, which the mailboxes show: Gmail cuts the lines of a plain text that it sends at
     * about 78 characters, in the middle of the sentences. Only the addresses of the [site] become links.
     */
    internal fun toMime(
        sender: String,
        site: URI,
    ): String =
        listOf(
            "From: $sender",
            "To: $to",
            "Subject: ${encodedWords(subject)}",
            "MIME-Version: 1.0",
            "Content-Type: multipart/alternative; boundary=\"$BOUNDARY\"",
            "",
            part("plain", text),
            part("html", html(site)),
            "--$BOUNDARY--",
            "",
        ).joinToString("\r\n")

    private fun part(
        type: String,
        content: String,
    ): String =
        listOf(
            "--$BOUNDARY",
            "Content-Type: text/$type; charset=UTF-8",
            "Content-Transfer-Encoding: base64",
            "",
            Base64.getMimeEncoder().encodeToString(content.toByteArray()),
        ).joinToString("\r\n")

    /** The same text, with its line breaks and its links: never to an address that a customer typed, as their name. */
    private fun html(site: URI): String {
        // With the "/" after the host: else another host could start with the same letters. Of what is escaped, only
        // "&" is part of an address.
        val link = Regex(Regex.escape(HtmlUtils.htmlEscape("${site.resolve("/")}")) + "(?:[^\\s<&]|&amp;)*")
        val lines = HtmlUtils.htmlEscape(text.trimEnd(), "UTF-8").replace("\n", "<br>\n")
        val content = link.replace(lines, "<a href=\"$0\">$0</a>")
        return "<!DOCTYPE html>\n<html lang=\"fr\"><body>\n$content\n</body></html>\n"
    }

    private companion object {
        /** At most 44 bytes of UTF-8, so that an encoded word stays under the 75 characters of RFC 2047. */
        const val CODE_POINTS_PER_WORD = 11

        /** Between the parts: never in them, as base64 has no "_". */
        const val BOUNDARY = "=_ramonage"

        fun encodedWords(text: String): String =
            text
                .codePoints()
                .toArray()
                .toList()
                .chunked(CODE_POINTS_PER_WORD) { String(it.toIntArray(), 0, it.size) }
                .joinToString("\r\n ") { "=?UTF-8?B?${Base64.getEncoder().encodeToString(it.toByteArray())}?=" }
    }
}

/** Writes one kind of email, when it is sent: a bean of the feature that asks for it. */
interface EmailWriter {
    /** The name of the kind, kept in the queue: 50 characters at most, never changed once used. */
    val kind: String

    /**
     * The email for the customer as they are now, or null when there is nothing to send any more; [changeId] is the
     * change of the history that it tells, if any.
     */
    fun write(
        customerId: UUID,
        changeId: Long? = null,
    ): EmailMessage?
}

/** Sends an email now, or throws. */
fun interface EmailSender {
    fun send(email: EmailMessage)
}

/**
 * Sends the email that [write] gives, if any, and returns why it could not, in a form that can be logged; null once
 * done.
 */
fun EmailSender.failureOf(write: () -> EmailMessage?): String? =
    try {
        write()?.let(::send)
        null
    } catch (failure: SyncFailure) {
        failure.reason.value
    } catch (
        // Anything else, such as a kind that nobody writes any more. Its message may hold the address.
        @Suppress("TooGenericExceptionCaught") error: Exception,
    ) {
        error.javaClass.simpleName
    }
