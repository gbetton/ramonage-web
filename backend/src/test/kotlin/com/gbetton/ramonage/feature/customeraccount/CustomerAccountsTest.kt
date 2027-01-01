package com.gbetton.ramonage.feature.customeraccount

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.feature.auth.CustomerAccounts
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerInput
import com.gbetton.ramonage.feature.customer.anotherPhone
import com.gbetton.ramonage.feature.email.EmailMessage
import com.gbetton.ramonage.feature.email.EmailQueue
import com.gbetton.ramonage.feature.email.EmailSender
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.crypto.factory.PasswordEncoderFactories
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** From the address typed to the password saved. Skipped on machines without Docker; CI always runs it. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class CustomerAccountsTest(
    @Autowired private val requests: CustomerLinkRequests,
    @Autowired private val emails: EmailQueue,
    @Autowired private val passwords: CustomerPasswords,
    @Autowired private val cleaning: CustomerLinkCleaning,
    @Autowired private val customers: CustomerBook,
    @Autowired private val jdbcClient: JdbcClient,
) {
    @Autowired
    private lateinit var googleAccounts: CustomerGoogleAccounts

    @Autowired
    private lateinit var signIns: CustomerSignInDates

    @MockkBean
    private lateinit var sender: EmailSender

    @MockkBean
    private lateinit var accounts: CustomerAccounts

    // Nothing runs in the background: each test does.
    @MockkBean(relaxed = true)
    private lateinit var dispatcher: BackgroundDispatcher

    private val encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder()
    private val sent = mutableListOf<EmailMessage>()

    @BeforeEach
    fun startEmpty() {
        jdbcClient.sql("DELETE FROM customer").update()
        jdbcClient.sql("DELETE FROM customer_link_request").update()
        setContact("contact@example.com")
        every { accounts.areOpen() } returns true
        every { sender.send(any()) } answers { sent += firstArg<EmailMessage>() }
    }

    private fun setContact(email: String?) {
        jdbcClient.sql("UPDATE company_settings SET email = :email").param("email", email).update()
    }

    private fun input(
        email: String?,
        lastName: String = "Durand",
    ) = CustomerInput(
        firstName = "Camille",
        lastName = lastName,
        phone = anotherPhone(),
        email = email,
        address = "Annecy",
        notes = null,
        inserts = emptySet(),
        fluePipe = false,
        heatingSystems = emptySet(),
    )

    private fun customer(email: String = CAMILLE): UUID = customers.create(input(email), Author.Admin(ADMIN)).id

    /** What the background does after a request. */
    private fun sendEmails() {
        requests.run()
        emails.run()
    }

    /** Asks for a link, and returns the token of the email received. */
    private fun receiveToken(
        email: String = CAMILLE,
        forgotten: Boolean = true,
    ): LinkToken {
        requests.add(email, forgotten)
        sendEmails()
        return LinkToken(checkNotNull(LINK.find(sent.last().text)).groupValues[1])
    }

    private fun count(table: String): Int =
        jdbcClient.sql("SELECT count(*) FROM $table").query(Int::class.java).single()

    private fun passwordHash(customerId: UUID): String? =
        jdbcClient
            .sql("SELECT password_hash FROM customer_account WHERE customer_id = :id")
            .param("id", customerId)
            .query(String::class.java)
            .optional()
            .orElse(null)

    @Test
    fun `opens the account of the customer with the link received, and keeps only hashes`() {
        val camille = customer()
        val token = receiveToken(forgotten = false)

        val email = sent.single()
        assertEquals(CAMILLE, email.to)
        assertEquals("Choisissez votre mot de passe", email.subject)
        assertTrue(email.text.contains("Il ne sert qu'une fois, pendant 1 heure."), email.text)
        assertTrue(email.text.contains("Écrivez-nous à contact@example.com."), email.text)
        assertEquals(CustomerPasswords.Outcome.Saved(LinkOwner(camille, CAMILLE)), passwords.choose(token, PASSWORD))

        val hash = checkNotNull(passwordHash(camille))
        assertTrue(hash.startsWith("{bcrypt}") && encoder.matches(PASSWORD, hash), hash)
        assertEquals(0, count("customer_link"))
    }

    @Test
    fun `has the same work done for an address that is no customer's, but sends nothing`() {
        customer()
        requests.add("paul@example.com", forgotten = false)
        requests.add("paul@example.com", forgotten = false)

        verify(exactly = 2) { dispatcher.dispatch(BackgroundWork.CUSTOMER_LINKS) }
        assertEquals(1, count("customer_link_request"))
        sendEmails()

        assertEquals(emptyList<EmailMessage>(), sent)
        assertEquals(0, count("customer_link_request"))
    }

    @Test
    fun `asks to write to the company when several records share the address`() {
        customer()
        customer("paul@example.com")
        // As before it was refused.
        jdbcClient.sql("UPDATE customer SET email = :email").param("email", CAMILLE).update()

        requests.add(CAMILLE, forgotten = false)
        sendEmails()

        val email = sent.single()
        assertEquals(CAMILLE, email.to)
        assertEquals("Votre espace client : écrivez-nous", email.subject)
        assertTrue(email.text.contains("Écrivez-nous à contact@example.com : nous corrigeons"), email.text)
        assertEquals(0, count("customer_link"))
    }

    @Test
    fun `writes no address to write to when none is set`() {
        setContact(null)
        customer()
        receiveToken()

        assertTrue(sent.single().text.contains("Une question ? Contactez-nous."), sent.single().text)
    }

    @Test
    fun `takes a link only once, even twice at the same time, and none of the others after it`() {
        val camille = customer()
        val first = receiveToken()
        val second = receiveToken()

        val outcomes =
            Executors.newFixedThreadPool(2).use { pool ->
                pool.invokeAll(List(2) { Callable { passwords.choose(second, PASSWORD) } }).map { it.get() }
            }

        assertEquals(
            setOf(CustomerPasswords.Outcome.Saved(LinkOwner(camille, CAMILLE)), CustomerPasswords.Outcome.InvalidLink),
            outcomes.toSet(),
        )
        assertEquals(CustomerPasswords.Outcome.InvalidLink, passwords.choose(first, PASSWORD))
    }

    @Test
    fun `keeps the link when the password is refused`() {
        val camille = customer()
        val token = receiveToken()

        assertEquals(CustomerPasswords.Outcome.InvalidPassword, passwords.choose(token, "ramonage"))
        assertEquals(CustomerPasswords.Outcome.Saved(LinkOwner(camille, CAMILLE)), passwords.choose(token, PASSWORD))
    }

    @Test
    fun `refuses an expired link, and deletes it at the end of the day`() {
        val camille = customer()
        val expired = receiveToken()
        jdbcClient.sql("UPDATE customer_link SET expires_at = now() - INTERVAL '1 second'").update()
        receiveToken()

        assertEquals(CustomerPasswords.Outcome.InvalidLink, passwords.choose(expired, PASSWORD))
        assertEquals(null, passwordHash(camille))
        assertEquals(2, count("customer_link"))
        cleaning.run()
        assertEquals(1, count("customer_link"))
    }

    @Test
    fun `gives a link valid for an hour`() {
        customer()
        receiveToken()

        val minutes =
            jdbcClient
                .sql("SELECT round(extract(EPOCH FROM expires_at - now()) / 60) FROM customer_link")
                .query(Int::class.java)
                .single()
        assertEquals(60, minutes)
    }

    @Test
    fun `changes the password of an account that has one`() {
        val camille = customer()
        passwords.choose(receiveToken(), PASSWORD)
        val token = receiveToken()

        assertEquals("Choisissez un nouveau mot de passe", sent.last().subject)
        assertTrue(sent.last().text.contains("/espace-client/mot-de-passe-oublie#${token.value}\n"), sent.last().text)
        assertTrue(sent.last().text.contains("votre mot de passe ne change pas"), sent.last().text)
        assertEquals(
            CustomerPasswords.Outcome.Saved(LinkOwner(camille, CAMILLE)),
            passwords.choose(token, "Un-autre-7"),
        )

        assertTrue(encoder.matches("Un-autre-7", passwordHash(camille)))
    }

    @Test
    fun `tells a customer who asks for a first password that they have one, without a link to change it`() {
        customer()
        passwords.choose(receiveToken(), PASSWORD)

        requests.add(CAMILLE, forgotten = false)
        sendEmails()

        val email = sent.last()
        assertEquals("Vous avez déjà un mot de passe", email.subject)
        assertTrue(email.text.contains("http://localhost:5173/espace-client/mot-de-passe-oublie\n"), email.text)
        assertTrue(email.text.contains("Écrivez-nous à contact@example.com."), email.text)
        assertEquals(0, count("customer_link"))
    }

    @Test
    fun `sends the link for a first password to a customer who says that they forgot it but has none`() {
        customer()

        receiveToken(forgotten = true)

        assertEquals("Choisissez votre mot de passe", sent.single().subject)
        assertTrue(sent.single().text.contains("/espace-client/mot-de-passe#"), sent.single().text)
    }

    @Test
    fun `sends the link for a first password to a customer who only signed in with Google, and keeps the account`() {
        val camille = customer()
        assertEquals(camille, googleAccounts.signIn("Camille@Example.com"))
        assertEquals(1, count("customer_account"))
        assertEquals(null, passwordHash(camille))

        for (forgotten in listOf(false, true)) {
            val token = receiveToken(forgotten = forgotten)
            assertEquals("Choisissez votre mot de passe", sent.last().subject)
            if (forgotten) passwords.choose(token, PASSWORD)
        }

        val hash = passwordHash(camille)
        assertTrue(encoder.matches(PASSWORD, hash))
        googleAccounts.signIn(CAMILLE)
        assertEquals(hash, passwordHash(camille))
    }

    @Test
    fun `tells when a customer last signed in, or nothing when it is not known`() {
        val camille = customer()
        assertNull(signIns.lastSignIn(camille))
        passwords.choose(receiveToken(), PASSWORD)
        assertNull(signIns.lastSignIn(camille))

        googleAccounts.signIn(CAMILLE)

        assertNotNull(signIns.lastSignIn(camille))
    }

    @Test
    fun `sends a single email for the last of the requests that wait for the same address`() {
        customer()
        passwords.choose(receiveToken(), PASSWORD)
        sent.clear()

        requests.add(CAMILLE, forgotten = false)
        requests.add(CAMILLE, forgotten = true)
        sendEmails()

        assertEquals(listOf("Choisissez un nouveau mot de passe"), sent.map { it.subject })
    }

    @Test
    fun `does not tell the new address of a record about the account that went with the previous one`() {
        val camille = customer()
        passwords.choose(receiveToken(), PASSWORD)
        sent.clear()
        requests.add(CAMILLE, forgotten = false)
        requests.run()

        customers.update(camille, input("autre@example.com"), Author.Admin(ADMIN))
        emails.run()

        assertEquals(emptyList<EmailMessage>(), sent)
    }

    @Test
    fun `has the account and the links go with the address of the record, and stay with any other change`() {
        val camille = customer()
        passwords.choose(receiveToken(), PASSWORD)
        val token = receiveToken()

        customers.update(camille, input(CAMILLE, lastName = "Martin"), Author.Admin(ADMIN))
        assertEquals(listOf(1, 1), listOf(count("customer_account"), count("customer_link")))

        customers.update(camille, input("autre@example.com"), Author.Admin(ADMIN))
        assertEquals(listOf(0, 0), listOf(count("customer_account"), count("customer_link")))
        assertEquals(CustomerPasswords.Outcome.InvalidLink, passwords.choose(token, PASSWORD))
    }

    @Test
    fun `refuses a link sent to an address that the record has no more`() {
        val camille = customer()
        val token = receiveToken()
        // As when the address changes just before the link is kept: it is not there yet to be deleted.
        jdbcClient.sql("UPDATE customer SET email = 'autre@example.com'").update()

        assertEquals(CustomerPasswords.Outcome.InvalidLink, passwords.choose(token, PASSWORD))
        assertEquals(null, passwordHash(camille))
    }

    @Test
    fun `has the account and the links go with a record left without an address, or deleted`() {
        val camille = customer()
        passwords.choose(receiveToken(), PASSWORD)
        receiveToken()
        customers.update(camille, input(email = null), Author.Admin(ADMIN))
        assertEquals(listOf(0, 0), listOf(count("customer_account"), count("customer_link")))

        val paul = customer("paul@example.com")
        passwords.choose(receiveToken("paul@example.com"), PASSWORD)
        receiveToken("paul@example.com")
        customers.delete(paul, Author.Admin(ADMIN))
        assertEquals(listOf(0, 0), listOf(count("customer_account"), count("customer_link")))
    }

    @Test
    fun `sends no link once the customer accounts are closed, even one already asked for`() {
        customer()
        requests.add(CAMILLE, forgotten = false)
        requests.run()
        requests.add(CAMILLE, forgotten = false)
        every { accounts.areOpen() } returns false

        sendEmails()

        assertEquals(emptyList<EmailMessage>(), sent)
        assertEquals(listOf(0, 0), listOf(count("customer_link_request"), count("email_queue")))
    }

    companion object {
        private const val ADMIN = "admin@example.com"
        private const val CAMILLE = "camille@example.com"
        private const val PASSWORD = "Cheminée-74"
        private val LINK = Regex("http://localhost:5173/espace-client/mot-de-passe(?:-oublie)?#([A-Za-z0-9_-]+)\n")

        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
