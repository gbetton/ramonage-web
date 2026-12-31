package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.feature.appointment.AppointmentCustomer
import com.gbetton.ramonage.feature.appointment.AppointmentFields
import com.gbetton.ramonage.feature.appointment.AppointmentStore
import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.auth.CustomerAccounts
import com.gbetton.ramonage.feature.company.CompanySettings
import com.gbetton.ramonage.feature.company.CompanySettingsStore
import com.gbetton.ramonage.feature.customer.CustomerStore
import com.gbetton.ramonage.feature.email.CustomerEmails
import com.gbetton.ramonage.feature.email.EmailProperties
import com.gbetton.ramonage.feature.services.ServiceKind
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.context.support.ResourceBundleMessageSource
import java.net.URI
import java.time.Instant
import java.util.UUID

class RequestEmailsTest {
    private val customers = mockk<CustomerStore>()
    private val accounts = mockk<CustomerAccounts>()
    private val company = mockk<CompanySettingsStore>()
    private val requests = mockk<AppointmentRequestStore>()
    private val appointments = mockk<AppointmentStore>()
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
    private val accepted = RequestAcceptedEmail(emails, requests, appointments)
    private val refused = RequestRefusedEmail(emails, requests)

    private val customerId = UUID.randomUUID()
    private val camille =
        AppointmentCustomer(
            customerId,
            "Camille",
            "Durand",
            "06 39 98 00 01",
            "12 Rue des Lilas 74000 Annecy",
            hasEmail = true,
        )

    // On a Tuesday, from 10 h to 11 h 30 in the time of France.
    private val visit =
        AppointmentFields(
            customerId,
            Instant.parse("2027-01-19T09:00:00Z"),
            90,
            "Sonnez au portail.",
            setOf(ServiceKind.ROOF_CLEANING),
        )

    private fun setUp(
        email: String? = "camille@example.com",
        contact: String? = "contact@example.com",
        open: Boolean = true,
        appointment: AppointmentFields? = visit,
    ) {
        every { customers.find(customerId)?.fields?.email } returns email
        every { company.find() } returns CompanySettings(phone = null, email = contact)
        every { accounts.areOpen() } returns open
        val stored = appointment?.let { StoredAppointment(UUID.randomUUID(), it, camille) }
        every { requests.findAcceptedAppointment(customerId) } returns stored?.id
        if (stored != null) every { appointments.find(stored.id) } returns stored
    }

    @Test
    fun `gives the date, the times and the service of an accepted request, with a link to the customer space`() {
        setUp()

        val email = checkNotNull(accepted.write(customerId))

        assertEquals("camille@example.com", email.to)
        assertEquals("Rendez-vous confirmé : mardi 19 janvier à 10 h", email.subject)
        assertEquals(
            """
            Bonjour,

            Votre demande est acceptée. Voici votre rendez-vous :

            Date : mardi 19 janvier 2027
            Heure : de 10 h à 11 h 30
            Prestation : nettoyage de toit

            Retrouvez-le dans votre espace client :
            https://example.com/espace-client

            Un empêchement ? Écrivez-nous à contact@example.com.

            """.trimIndent(),
            email.text,
        )
    }

    @Test
    fun `names both services, and leaves out the space while it is closed and the contact address when not set`() {
        setUp(contact = null, open = false, appointment = visit.copy(services = ServiceKind.entries.reversed().toSet()))

        val text = checkNotNull(accepted.write(customerId)).text

        assertTrue("Prestations : ramonage, nettoyage de toit\n\nUn empêchement ? Contactez-nous.\n" in text, text)
        assertFalse("espace-client" in text, text)
    }

    @Test
    fun `writes nothing once the appointment or the address of the customer is gone`() {
        setUp(appointment = null)
        assertNull(accepted.write(customerId))

        setUp(email = null)
        assertNull(accepted.write(customerId))
    }

    private fun latest(
        slots: Int,
        state: RequestState = RequestState.REFUSED,
    ) {
        val starts = List(slots) { visit.startsAt.plusSeconds(it * 86_400L) }
        every { requests.findLatest(customerId) } returns
            StoredAppointmentRequest(AppointmentRequest(visit.services, starts), state)
    }

    @Test
    fun `invites the customer whose request is refused to choose other slots`() {
        setUp()
        latest(slots = 2)

        val email = checkNotNull(refused.write(customerId))

        assertEquals("camille@example.com", email.to)
        assertEquals("Choisissez d'autres créneaux pour votre rendez-vous", email.subject)
        assertEquals(
            """
            Bonjour,

            Nous ne sommes disponibles à aucun des créneaux que vous avez demandés.

            Pour en choisir d'autres, ouvrez ce lien :
            https://example.com/espace-client/rendez-vous

            Une question ? Écrivez-nous à contact@example.com.

            """.trimIndent(),
            email.text,
        )

        latest(slots = 1)
        val single = checkNotNull(refused.write(customerId)).text
        assertTrue("Nous ne sommes pas disponibles au créneau que vous avez demandé.\n" in single, single)
    }

    @Test
    fun `invites nobody once another request is sent, without an address, or while the space is closed`() {
        setUp()
        latest(slots = 1, RequestState.WAITING)
        assertNull(refused.write(customerId))

        latest(slots = 1)
        setUp(email = null)
        assertNull(refused.write(customerId))
        setUp(open = false)
        assertNull(refused.write(customerId))
    }
}
