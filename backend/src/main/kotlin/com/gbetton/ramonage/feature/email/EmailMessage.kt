package com.gbetton.ramonage.feature.email

import com.gbetton.ramonage.common.EmailAddress
import com.gbetton.ramonage.feature.contacts.SyncFailure
import java.util.Base64
import java.util.UUID

/** An email in plain text, to one person. */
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

    /** The email as it goes over the Internet (RFC 5322), in ASCII: the subject and the text are encoded. */
    internal fun toMime(sender: String): String =
        listOf(
            "From: $sender",
            "To: $to",
            "Subject: ${encodedWords(subject)}",
            "MIME-Version: 1.0",
            "Content-Type: text/plain; charset=UTF-8",
            "Content-Transfer-Encoding: base64",
            "",
            Base64.getMimeEncoder().encodeToString(text.toByteArray()),
        ).joinToString("\r\n")

    private companion object {
        /** At most 44 bytes of UTF-8, so that an encoded word stays under the 75 characters of RFC 2047. */
        const val CODE_POINTS_PER_WORD = 11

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
