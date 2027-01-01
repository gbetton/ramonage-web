package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.feature.auth.CustomerGoogleSignIn
import com.gbetton.ramonage.feature.contacts.FakeGoogle
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerInput
import com.gbetton.ramonage.feature.customer.anotherPhone
import com.gbetton.ramonage.feature.customeraccount.LinkToken
import com.gbetton.ramonage.feature.opening.SiteOpening
import com.gbetton.ramonage.feature.opening.SiteOpeningMemory
import com.gbetton.ramonage.feature.opening.SiteOpeningStore
import com.gbetton.ramonage.testing.GoogleTestTokens
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.web.util.UriComponentsBuilder
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Instant
import java.util.UUID

/**
 * The session of a customer, from the sign-in to its end, read back from the database at each request. Through a real
 * server, like a request forwarded by Firebase Hosting. Skipped on machines without Docker; CI always runs it.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class CustomerSessionTest(
    @Autowired private val customers: CustomerBook,
    @Autowired private val encoder: PasswordEncoder,
    @Autowired private val opening: SiteOpeningStore,
    @Autowired private val openingMemory: SiteOpeningMemory,
    @Autowired private val jdbcClient: JdbcClient,
    @LocalServerPort private val port: Int,
) {
    private val http = HttpClient.newHttpClient()
    private val cookies = mutableMapOf<String, String>()
    private lateinit var camille: UUID

    // One per test, as the count of the sign-ins outlasts a test.
    private val clientAddress = "203.0.113.${nextAddress++}"

    private fun input(email: String) =
        CustomerInput(
            firstName = "Camille",
            lastName = "Durand",
            phone = anotherPhone(),
            email = email,
            address = "Annecy",
            notes = null,
            inserts = emptySet(),
            fluePipe = false,
            heatingSystems = emptySet(),
        )

    @BeforeEach
    fun openAccount() {
        opening.save(SiteOpening(publicSite = true, customerAccount = true), by = ADMIN)
        openingMemory.forget()
        jdbcClient.sql("DELETE FROM customer").update()
        jdbcClient.sql("DELETE FROM spring_session").update()
        camille = customers.create(input(EMAIL), Author.Admin(ADMIN)).id
        saveAccount(camille)
    }

    private fun saveAccount(customerId: UUID) {
        jdbcClient
            .sql("INSERT INTO customer_account (customer_id, password_hash) VALUES (:id, :hash)")
            .param("id", customerId)
            .param("hash", encoder.encode(PASSWORD))
            .update()
    }

    /** Calls a route of the API: see [send]. */
    private fun call(
        path: String,
        body: String? = null,
        method: String = "POST",
    ) = send("/api$path", body, method)

    /** Sends a request with the cookies kept, a change if it has a [body], and keeps the cookies of the answer. */
    private fun send(
        path: String,
        body: String? = null,
        method: String = "POST",
    ): HttpResponse<String> {
        val request =
            HttpRequest
                .newBuilder(
                    URI("http://localhost:$port$path"),
                ).header("X-Forwarded-For", clientAddress)
        cookies["__session"]?.let { request.header("Cookie", "__session=$it") }
        if (body != null) {
            request
                .header("X-XSRF-TOKEN", checkNotNull(cookies["XSRF-TOKEN"]))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body))
        }
        val response = http.send(request.build(), HttpResponse.BodyHandlers.ofString())
        response.headers().allValues("Set-Cookie").forEach {
            cookies[it.substringBefore('=')] = it.substringAfter('=').substringBefore(';')
        }
        return response
    }

    /** The status of a sign-in, in a session opened for it. */
    private fun signIn(
        email: String = EMAIL,
        password: String = PASSWORD,
    ): Int {
        call("/instance")
        return call("/customer-sign-in", """{"email": "$email", "password": "$password"}""").statusCode()
    }

    private fun redirectionOf(path: String): String = send(path).headers().firstValue("Location").orElseThrow()

    /** Goes to Google and comes back signed in with [email], then returns where the browser is sent. */
    private fun signInWithGoogle(
        email: String,
        verified: Boolean = true,
        purpose: String = "",
    ): String {
        val consent =
            UriComponentsBuilder
                .fromUriString(
                    redirectionOf(CustomerGoogleSignIn.START_PATH + purpose),
                ).build()
        val asked = consent.queryParams.toSingleValueMap()
        // Never the contacts, the calendar nor the emails, which only an administrator is asked for.
        assertEquals(setOf("openid", "profile", "email"), asked["scope"]?.split("%20")?.toSet())
        assertEquals("select_account", asked["prompt"])
        val now = Instant.now()
        val payload =
            GoogleIdToken
                .Payload()
                .setEmail(email)
                .setEmailVerified(verified)
                .setIssuer("https://accounts.google.com")
                .setAudience(asked["client_id"])
                .setSubject("42")
                .setIssuedAtTimeSeconds(now.epochSecond)
                .setExpirationTimeSeconds(now.epochSecond + 3600)
                .setNonce(asked["nonce"])
        google.answer(
            "/token",
            """{"access_token": "ya29.a", "token_type": "Bearer", "expires_in": 3599,
                "id_token": "${GoogleTestTokens.sign(payload)}"}""",
        )
        google.answer("/userinfo", """{"sub": "42", "email": "$email", "email_verified": $verified}""")
        return redirectionOf("${CustomerGoogleSignIn.RETURN_PATH}?code=code-1&state=${asked["state"]}")
    }

    private fun hasSignedInOnce(): Boolean =
        jdbcClient.sql("SELECT count(last_sign_in_at) > 0 FROM customer_account").query(Boolean::class.java).single()

    @Test
    fun `signs in with the address and the password, however they are typed, and keeps when`() {
        assertFalse(hasSignedInOnce())

        // The accent apart from its letter, as some keyboards write it.
        assertEquals(204, signIn(" Camille@Example.com ", "Chemine\u0301e-74"))

        assertTrue(hasSignedInOnce())
    }

    @Test
    fun `signs nobody in with a wrong password, nor with an address without an account`() {
        customers.create(input("paul@example.com"), Author.Admin(ADMIN))

        for ((email, password) in listOf(EMAIL to "Un-autre-7", EMAIL to "", "paul@example.com" to PASSWORD)) {
            assertEquals(401, signIn(email, password), email)
        }
        assertEquals(401, signIn("not an address"))
        assertEquals(401, call("/customer-space/me").statusCode())
        assertFalse(hasSignedInOnce())
    }

    @Test
    fun `signs nobody in with an address that two accounts would have`() {
        val paul = customers.create(input("paul@example.com"), Author.Admin(ADMIN)).id
        saveAccount(paul)
        // CustomerBook refuses it.
        jdbcClient.sql("UPDATE customer SET email = :email").param("email", EMAIL).update()

        assertEquals(401, signIn())
    }

    @Test
    fun `keeps the customer signed in, by their id, until they sign out`() {
        assertEquals(204, signIn())

        repeat(2) { assertTrue(call("/customer-space/me").body().contains("Camille")) }
        // What finds the sessions of a customer, to close them.
        val names = jdbcClient.sql("SELECT principal_name FROM spring_session").query(String::class.java).list()
        assertEquals(listOf(camille.toString()), names.filterNotNull())

        assertEquals(204, call("/logout", "").statusCode())
        assertEquals(401, call("/customer-space/me").statusCode())
    }

    @Test
    fun `lets the customer change how to reach them, and keeps that they did`() {
        assertEquals(204, signIn())

        val body = """{"phone": "04 50 11 22 33", "address": "Thônes"}"""
        assertEquals(200, call("/customer-space/contact-details", body, method = "PUT").statusCode())

        val shown = call("/customer-space/me").body()
        assertTrue(shown.contains("04 50 11 22 33") && shown.contains("Thônes"), shown)
        val authors =
            jdbcClient
                .sql(
                    "SELECT updated_by FROM customer WHERE id = :id UNION ALL " +
                        "SELECT done_by FROM change_log WHERE record_id = :id AND action = 'update'",
                ).param("id", camille)
                .query(String::class.java)
                .list()
        assertEquals(listOf("customer", "customer"), authors)
    }

    @Test
    fun `deletes the customer at their request, signed out of every device`() {
        // Another address, as the count of the sign-ins with each one outlasts a test.
        val email = "zoe@example.com"
        val zoe = customers.create(input(email), Author.Admin(ADMIN)).id
        saveAccount(zoe)
        val devices =
            List(2) {
                cookies.clear()
                assertEquals(204, signIn(email))
                cookies.toMap()
            }

        assertEquals(204, call("/customer-space/account", "", method = "DELETE").statusCode())

        assertEquals(listOf(camille), customers.list().map { it.id })
        assertEquals(0, jdbcClient.sql("SELECT count(*) FROM spring_session").query(Int::class.java).single())
        val statuses =
            devices.map {
                cookies.putAll(it)
                call("/customer-space/me").statusCode()
            }
        assertEquals(listOf(401, 401), statuses)
        cookies.clear()
        assertEquals(401, signIn(email))
        // The history tells who deleted the customer, not their name.
        val deletions =
            jdbcClient
                .sql(
                    "SELECT done_by || ':' || customer_name FROM change_log " +
                        "WHERE customer_id = :id AND action = 'delete'",
                ).param("id", zoe)
                .query(String::class.java)
                .list()
        assertEquals(listOf("customer:"), deletions)
    }

    @Test
    fun `signs the customer out once their record has another address`() {
        assertEquals(204, signIn())
        assertEquals(200, call("/customer-space/me").statusCode())

        customers.update(camille, input("autre@example.com"), Author.Admin(ADMIN))

        assertEquals(401, call("/customer-space/me").statusCode())
    }

    @Test
    fun `signs the customer out of every device once they change their password, and nobody else`() {
        saveAccount(customers.create(input("paul@example.com"), Author.Admin(ADMIN)).id)
        val devices =
            listOf(EMAIL, EMAIL, "paul@example.com").map {
                cookies.clear()
                assertEquals(204, signIn(it))
                cookies.toMap()
            }

        // From the browser of the first device, still signed in.
        cookies.putAll(devices.first())
        val token = LinkToken.create()
        jdbcClient
            .sql("INSERT INTO customer_link VALUES (:hash, :id, :email, now() + INTERVAL '1 hour')")
            .params(mapOf("hash" to token.hash, "id" to camille, "email" to EMAIL))
            .update()
        val body = """{"token": "${token.value}", "password": "Un-autre-7"}"""
        assertEquals(204, call("/customer-sign-in/password", body).statusCode())

        val statuses =
            devices.map {
                cookies.putAll(it)
                call("/customer-space/me").statusCode()
            }
        assertEquals(listOf(401, 401, 200), statuses)
        cookies.clear()
        assertEquals(listOf(401, 204), listOf(signIn(), signIn(password = "Un-autre-7")))
    }

    @Test
    fun `signs in with Google, as a customer and never an administrator, without a password`() {
        val paul = customers.create(input("admin@example.com"), Author.Admin(ADMIN)).id

        // The address of the primary administrator too: on this side, it only opens the customer space.
        assertEquals("/espace-client", signInWithGoogle("Admin@Example.com"))

        assertEquals(200, call("/customer-space/me").statusCode())
        assertEquals(listOf(403, 403), listOf("/customers", "/me").map { call(it).statusCode() })
        assertTrue(call("/session").body().contains(""""signedInAs":"customer""""))
        val names = jdbcClient.sql("SELECT principal_name FROM spring_session").query(String::class.java).list()
        assertEquals(listOf(paul.toString()), names.filterNotNull())
        // The token given to the browser is the one the session keeps.
        assertEquals(204, call("/logout", "").statusCode())
        assertEquals(401, signIn("admin@example.com", ""))
    }

    @Test
    fun `leads a customer who came for an appointment to the free slots, even after a failure, and only then`() {
        val purpose = "?pour=rendez-vous"

        assertEquals(
            "/espace-client/connexion?erreur=compte-inconnu&pour=rendez-vous",
            signInWithGoogle("guest@example.com", purpose = purpose),
        )
        assertEquals("/espace-client/rendez-vous", signInWithGoogle(EMAIL, purpose = purpose))
        assertEquals(200, call("/customer-space/me").statusCode())

        // Left unfinished, then started again from the space itself.
        cookies.clear()
        redirectionOf(CustomerGoogleSignIn.START_PATH + purpose)
        assertEquals("/espace-client", signInWithGoogle(EMAIL, purpose = "?pour=autre-chose"))
    }

    @Test
    fun `keeps the password of a customer who signs in with Google`() {
        assertEquals("/espace-client", signInWithGoogle(EMAIL))

        assertTrue(hasSignedInOnce())
        cookies.clear()
        assertEquals(204, signIn())
    }

    @Test
    fun `signs nobody in with a Google account that is no customer's, not verified, or shared by two records`() {
        val refused = "/espace-client/connexion?erreur=compte-inconnu"

        assertEquals(refused, signInWithGoogle("guest@example.com"))
        assertEquals(refused, signInWithGoogle(EMAIL, verified = false))
        customers.create(input("paul@example.com"), Author.Admin(ADMIN))
        // CustomerBook refuses it.
        jdbcClient.sql("UPDATE customer SET email = :email").param("email", EMAIL).update()
        assertEquals(refused, signInWithGoogle(EMAIL))

        assertEquals(listOf(401, 401), listOf("/customer-space/me", "/me").map { call(it).statusCode() })
        assertFalse(hasSignedInOnce())
    }

    @Test
    fun `sends the customer back to the sign-in when Google signs nobody in`() {
        redirectionOf(CustomerGoogleSignIn.START_PATH)

        assertEquals(
            "/espace-client/connexion?erreur=echec",
            redirectionOf("${CustomerGoogleSignIn.RETURN_PATH}?error=access_denied&state=made-up"),
        )
    }

    @Test
    fun `closes the sign-in with Google with the customer accounts`() {
        opening.save(SiteOpening(publicSite = true, customerAccount = false), by = ADMIN)
        openingMemory.forget()

        for (path in listOf(CustomerGoogleSignIn.START_PATH, CustomerGoogleSignIn.RETURN_PATH)) {
            assertEquals("/espace-client/connexion", redirectionOf(path))
        }
        assertTrue(redirectionOf("/oauth2/authorization/google").startsWith("https://accounts.google.com/"))
    }

    companion object {
        private val google = FakeGoogle().apply { answer("/keys", GoogleTestTokens.googleKeySet()) }

        @DynamicPropertySource
        @JvmStatic
        fun useFakeGoogle(properties: DynamicPropertyRegistry) {
            val provider = "spring.security.oauth2.client.provider.google"
            properties.add("$provider.token-uri") { "${google.url}/token" }
            properties.add("$provider.jwk-set-uri") { "${google.url}/keys" }
            properties.add("$provider.user-info-uri") { "${google.url}/userinfo" }
        }

        @AfterAll
        @JvmStatic
        fun stopGoogle() = google.close()

        private var nextAddress = 1
        private const val ADMIN = "admin@example.com"
        private const val EMAIL = "camille@example.com"
        private const val PASSWORD = "Cheminée-74"

        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
