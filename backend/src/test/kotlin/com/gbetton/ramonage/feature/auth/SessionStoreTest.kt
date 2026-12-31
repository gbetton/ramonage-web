package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundRuns
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.oauth2.core.oidc.OidcIdToken
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Instant
import java.util.Base64

/**
 * The sessions are kept in the database, under the __session cookie, the only one Firebase Hosting forwards; the
 * CSRF token is checked against the session, as the XSRF-TOKEN cookie does not reach the back end there. Through a
 * real server: the session cookie is set up only with one. Skipped on machines without Docker; CI always runs it.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class SessionStoreTest(
    @Autowired private val jdbcClient: JdbcClient,
    @Autowired private val runs: BackgroundRuns,
    @LocalServerPort private val port: Int,
) {
    private val http = HttpClient.newHttpClient()

    @MockkBean
    private lateinit var googleIdTokenCheck: GoogleIdTokenCheck

    // Nothing runs in the background meanwhile: the test does the daily work itself.
    @Suppress("UnusedPrivateProperty")
    @MockkBean(relaxed = true)
    private lateinit var dispatcher: BackgroundDispatcher

    /** The cookies an answer sets: their values by name, and the whole header of the session cookie. */
    private class Visit(
        response: HttpResponse<*>,
    ) {
        private val headers = response.headers().allValues("Set-Cookie")
        val cookies: Map<String, String> =
            headers.associate { it.substringBefore('=') to it.substringAfter('=').substringBefore(';') }
        val sessionCookie: String = header("__session")
        val xsrfCookie: String by lazy { header("XSRF-TOKEN") }

        private fun header(name: String) =
            checkNotNull(headers.singleOrNull { it.startsWith("$name=") }) { headers.toString() }
    }

    /** Opens a session; [behindHttps]: as forwarded by Firebase Hosting and Cloud Run, which received it in HTTPS. */
    private fun visit(behindHttps: Boolean = false) =
        Visit(
            http.send(
                HttpRequest
                    .newBuilder(URI("http://localhost:$port/api/instance"))
                    .apply { if (behindHttps) header("X-Forwarded-Proto", "https") }
                    .build(),
                HttpResponse.BodyHandlers.discarding(),
            ),
        )

    // Like a request forwarded by Firebase Hosting: the session cookie only, and the token in its header.
    private fun signOut(
        session: String,
        token: String,
    ): Int =
        http
            .send(
                HttpRequest
                    .newBuilder(URI("http://localhost:$port/api/logout"))
                    .header("Cookie", "__session=$session")
                    .header("X-XSRF-TOKEN", token)
                    .POST(HttpRequest.BodyPublishers.noBody())
                    .build(),
                HttpResponse.BodyHandlers.discarding(),
            ).statusCode()

    @Test
    fun `keeps the session in the database, under the __session cookie`() {
        val visit = visit()
        val session = checkNotNull(visit.cookies["__session"])

        assertTrue(isStored(visit))
        // Sent on the redirect back from Google, never on requests from other sites.
        assertTrue(visit.sessionCookie.contains("SameSite=Lax"), visit.sessionCookie)
        assertEquals(204, signOut(session, checkNotNull(visit.cookies["XSRF-TOKEN"])))
    }

    @Test
    fun `marks the cookies Secure when the request came in HTTPS`() {
        val deployed = visit(behindHttps = true)
        val local = visit()

        assertTrue(deployed.sessionCookie.contains("; Secure"), deployed.sessionCookie)
        assertTrue(deployed.xsrfCookie.contains("; Secure"), deployed.xsrfCookie)
        // Locally, in plain HTTP, a Secure cookie would not come back.
        assertFalse(local.sessionCookie.contains("; Secure"), local.sessionCookie)
    }

    @Test
    fun `keeps a signed-in session, read back from the database`() {
        val now = Instant.now()
        val claims = mapOf<String, Any>("sub" to "123", "email" to "admin@example.com", "email_verified" to true)
        every { googleIdTokenCheck.verify(ID_TOKEN) } returns
            DefaultOidcUser(emptyList(), OidcIdToken(ID_TOKEN, now, now.plusSeconds(3600), claims))
        val visit = visit()

        // Signed in from the Android app: the session then holds the administrator, written in the database.
        val signIn =
            Visit(
                http.send(
                    HttpRequest
                        .newBuilder(URI("http://localhost:$port/api/sign-in/google"))
                        .header("Cookie", "__session=${visit.cookies["__session"]}")
                        .header("X-XSRF-TOKEN", checkNotNull(visit.cookies["XSRF-TOKEN"]))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("""{"idToken":"$ID_TOKEN"}"""))
                        .build(),
                    HttpResponse.BodyHandlers.discarding(),
                ),
            )
        val me =
            http.send(
                HttpRequest
                    .newBuilder(URI("http://localhost:$port/api/me"))
                    .header("Cookie", "__session=${signIn.cookies["__session"]}")
                    .build(),
                HttpResponse.BodyHandlers.ofString(),
            )

        assertEquals(200, me.statusCode())
        assertTrue(me.body().contains("admin@example.com"), me.body())
    }

    @Test
    fun `opens no session for a request that does not need one, nor for a refused one`() {
        val before = sessionCount()

        for ((path, status) in listOf("status" to 200, "me" to 401)) {
            val response =
                http.send(
                    HttpRequest.newBuilder(URI("http://localhost:$port/api/$path")).build(),
                    HttpResponse.BodyHandlers.discarding(),
                )

            assertEquals(status, response.statusCode())
            assertTrue(response.headers().allValues("Set-Cookie").none { it.startsWith("__session=") }, path)
        }
        assertEquals(before, sessionCount())
    }

    @Test
    fun `deletes the expired sessions with the daily work, and keeps the others`() {
        val expired = visit()
        val open = visit()
        jdbcClient
            .sql("UPDATE spring_session SET expiry_time = :past WHERE session_id = :id")
            .param("past", Instant.now().minusSeconds(1).toEpochMilli())
            .param("id", sessionId(expired))
            .update()

        assertTrue(runs.runAlone(BackgroundWork.DAILY))

        assertFalse(isStored(expired))
        assertTrue(isStored(open))
    }

    /** The cookie holds the session id, in Base64. */
    private fun sessionId(visit: Visit) = String(Base64.getDecoder().decode(checkNotNull(visit.cookies["__session"])))

    private fun isStored(visit: Visit): Boolean =
        jdbcClient
            .sql("SELECT count(*) FROM spring_session WHERE session_id = :id")
            .param("id", sessionId(visit))
            .query(Long::class.java)
            .single() == 1L

    private fun sessionCount(): Long =
        jdbcClient.sql("SELECT count(*) FROM spring_session").query(Long::class.java).single()

    @Test
    fun `refuses the CSRF token of another session`() {
        val first = visit()
        val second = visit()

        assertEquals(
            403,
            signOut(checkNotNull(second.cookies["__session"]), checkNotNull(first.cookies["XSRF-TOKEN"])),
        )
    }

    companion object {
        private const val ID_TOKEN = "made-up-token-of-admin"

        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
