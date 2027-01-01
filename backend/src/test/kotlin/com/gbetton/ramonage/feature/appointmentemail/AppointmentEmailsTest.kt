package com.gbetton.ramonage.feature.appointmentemail

import com.gbetton.ramonage.feature.auth.CustomerAccounts
import com.gbetton.ramonage.feature.company.CompanySettings
import com.gbetton.ramonage.feature.company.CompanySettingsStore
import com.gbetton.ramonage.feature.customer.CustomerStore
import com.gbetton.ramonage.feature.email.CustomerEmails
import com.gbetton.ramonage.feature.email.EmailProperties
import com.gbetton.ramonage.feature.history.AppointmentTime
import com.gbetton.ramonage.feature.history.Change
import com.gbetton.ramonage.feature.history.ChangeAction
import com.gbetton.ramonage.feature.history.ChangeSubject
import com.gbetton.ramonage.feature.history.InMemoryChangeLog
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.context.support.ResourceBundleMessageSource
import java.net.URI
import java.time.Instant
import java.util.UUID

class AppointmentEmailsTest {
    private val customers = mockk<CustomerStore>()
    private val accounts = mockk<CustomerAccounts>()
    private val company = mockk<CompanySettingsStore>()
    private val history = InMemoryChangeLog()
    private val emails =
        CustomerEmails(
            customers,
            accounts,
            company,
            EmailProperties(sender = "contact@example.com", siteUrl = URI.create("https://example.com")),
            ResourceBundleMessageSource().apply {
                setBasename("messages")
                setDefaultEncoding("UTF-8")
            },
        )
    private val cancelled = AppointmentCancelledEmail(emails, history)
    private val moved = AppointmentMovedEmail(emails, history)

    private val camille = UUID.randomUUID()

    // Tuesday from 10 h to 11 h, in winter, then Thursday from 14 h 30 to 16 h, in summer, in the time of France.
    private val tuesday = AppointmentTime(Instant.parse("2027-01-19T09:00:00Z"), 60)
    private val thursday = AppointmentTime(Instant.parse("2027-04-08T12:30:00Z"), 90)

    @BeforeEach
    fun setUp() = setUp(email = "camille@example.com")

    private fun setUp(
        email: String?,
        contact: String? = "contact@example.com",
        open: Boolean = true,
    ) {
        every { customers.find(camille)?.fields?.email } returns email
        every { company.find() } returns CompanySettings(phone = null, email = contact)
        every { accounts.areOpen() } returns open
    }

    private fun change(
        action: ChangeAction,
        time: AppointmentTime,
        previousTime: AppointmentTime? = null,
    ): Long =
        history.add(
            Change(
                subject = ChangeSubject.APPOINTMENT,
                recordId = UUID.randomUUID(),
                customerId = camille,
                customerName = "Camille Durand",
                action = action,
                time = time,
                previousTime = previousTime,
                by = "admin@example.com",
            ),
        )

    @Test
    fun `gives the date and the times of a cancelled appointment, with a link to ask for another slot`() {
        val email = checkNotNull(cancelled.write(camille, change(ChangeAction.DELETE, tuesday)))

        assertEquals("camille@example.com", email.to)
        assertEquals("Rendez-vous annulé : mardi 19 janvier à 10 h", email.subject)
        assertEquals(
            """
            Bonjour,

            Votre rendez-vous est annulé :

            Date : mardi 19 janvier 2027
            Heure : de 10 h à 11 h

            Pour demander un autre créneau, ouvrez ce lien :
            https://example.com/espace-client/rendez-vous

            Une question ? Écrivez-nous à contact@example.com.

            """.trimIndent(),
            email.text,
        )
    }

    @Test
    fun `gives the customer who lost their appointment to another one the time it had for them`() {
        val email =
            checkNotNull(cancelled.write(camille, change(ChangeAction.UPDATE, thursday, previousTime = tuesday)))

        assertEquals("Rendez-vous annulé : mardi 19 janvier à 10 h", email.subject)
        assertFalse("avril" in email.text, email.text)
    }

    @Test
    fun `gives the new and the previous dates of a moved appointment, with a link to the customer space`() {
        val email = checkNotNull(moved.write(camille, change(ChangeAction.UPDATE, thursday, previousTime = tuesday)))

        assertEquals("camille@example.com", email.to)
        assertEquals("Rendez-vous déplacé : jeudi 8 avril à 14 h 30", email.subject)
        assertEquals(
            """
            Bonjour,

            Votre rendez-vous est déplacé :

            Nouvelle date : jeudi 8 avril 2027, de 14 h 30 à 16 h
            Ancienne date : mardi 19 janvier 2027, de 10 h à 11 h

            Retrouvez-le dans votre espace client :
            https://example.com/espace-client

            Un empêchement ? Écrivez-nous à contact@example.com.

            """.trimIndent(),
            email.text,
        )
    }

    @Test
    fun `is sent without a link while the customer space is closed, nor the contact address when not set`() {
        setUp(email = "camille@example.com", contact = null, open = false)

        val cancellation = checkNotNull(cancelled.write(camille, change(ChangeAction.DELETE, tuesday))).text
        assertTrue(cancellation.endsWith("Heure : de 10 h à 11 h\n\nUne question ? Contactez-nous.\n"), cancellation)
        val move =
            checkNotNull(moved.write(camille, change(ChangeAction.UPDATE, thursday, previousTime = tuesday))).text
        assertTrue(move.endsWith("de 10 h à 11 h\n\nUn empêchement ? Contactez-nous.\n"), move)
    }

    @Test
    fun `writes nothing without an address, or once the history has forgotten the change`() {
        assertNull(cancelled.write(camille, changeId = 12))
        assertNull(moved.write(camille, changeId = 12))
        assertNull(moved.write(camille))

        setUp(email = null)
        assertNull(cancelled.write(camille, change(ChangeAction.DELETE, tuesday)))
        assertNull(moved.write(camille, change(ChangeAction.UPDATE, thursday, previousTime = tuesday)))
    }
}
