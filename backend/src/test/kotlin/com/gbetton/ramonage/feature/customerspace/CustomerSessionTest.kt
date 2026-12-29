package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerInput
import com.gbetton.ramonage.feature.customeraccount.LinkToken
import com.gbetton.ramonage.feature.opening.SiteOpening
import com.gbetton.ramonage.feature.opening.SiteOpeningMemory
import com.gbetton.ramonage.feature.opening.SiteOpeningStore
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
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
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

    private fun input(email: String) =
        CustomerInput(
            firstName = "Camille",
            lastName = "Durand",
            phone = "06 39 98 45 67",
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
        camille = customers.create(input(EMAIL), ADMIN).id
        saveAccount(camille)
    }

    private fun saveAccount(customerId: UUID) {
        jdbcClient
            .sql("INSERT INTO customer_account (customer_id, password_hash) VALUES (:id, :hash)")
            .param("id", customerId)
            .param("hash", encoder.encode(PASSWORD))
            .update()
    }

    /** Sends a request with the cookies kept, a change if it has a [body], and keeps the cookies of the answer. */
    private fun call(
        path: String,
        body: String? = null,
    ): HttpResponse<String> {
        val request = HttpRequest.newBuilder(URI("http://localhost:$port/api$path"))
        cookies["__session"]?.let { request.header("Cookie", "__session=$it") }
        if (body != null) {
            request
                .header("X-XSRF-TOKEN", checkNotNull(cookies["XSRF-TOKEN"]))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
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

    private fun hasSignedInOnce(): Boolean =
        jdbcClient.sql("SELECT last_sign_in_at IS NOT NULL FROM customer_account").query(Boolean::class.java).single()

    @Test
    fun `signs in with the address and the password, however they are typed, and keeps when`() {
        assertFalse(hasSignedInOnce())

        // The accent apart from its letter, as some keyboards write it.
        assertEquals(204, signIn(" Camille@Example.com ", "Chemine\u0301e-74"))

        assertTrue(hasSignedInOnce())
    }

    @Test
    fun `signs nobody in with a wrong password, nor with an address without an account`() {
        customers.create(input("paul@example.com"), ADMIN)

        for ((email, password) in listOf(EMAIL to "Un-autre-7", EMAIL to "", "paul@example.com" to PASSWORD)) {
            assertEquals(401, signIn(email, password), email)
        }
        assertEquals(401, signIn("not an address"))
        assertEquals(401, call("/customer-space/me").statusCode())
        assertFalse(hasSignedInOnce())
    }

    @Test
    fun `signs nobody in with an address that two accounts would have`() {
        val paul = customers.create(input("paul@example.com"), ADMIN).id
        saveAccount(paul)
        // CustomerBook refuses it.
        jdbcClient.sql("UPDATE customer SET email = :email").param("email", EMAIL).update()

        assertEquals(401, signIn())
    }

    @Test
    fun `keeps the customer signed in, by their id, until they sign out`() {
        assertEquals(204, signIn())

        repeat(2) { assertEquals("""{"lastName":"Durand","firstName":"Camille"}""", call("/customer-space/me").body()) }
        // What finds the sessions of a customer, to close them.
        val names = jdbcClient.sql("SELECT principal_name FROM spring_session").query(String::class.java).list()
        assertEquals(listOf(camille.toString()), names.filterNotNull())

        assertEquals(204, call("/logout", "").statusCode())
        assertEquals(401, call("/customer-space/me").statusCode())
    }

    @Test
    fun `signs the customer out once their record has another address`() {
        assertEquals(204, signIn())
        assertEquals(200, call("/customer-space/me").statusCode())

        customers.update(camille, input("autre@example.com"), ADMIN)

        assertEquals(401, call("/customer-space/me").statusCode())
    }

    @Test
    fun `signs the customer out of every device once they change their password, and nobody else`() {
        saveAccount(customers.create(input("paul@example.com"), ADMIN).id)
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

    companion object {
        private const val ADMIN = "admin@example.com"
        private const val EMAIL = "camille@example.com"
        private const val PASSWORD = "Cheminée-74"

        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
