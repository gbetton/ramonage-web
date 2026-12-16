package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.mock.web.MockHttpSession
import org.springframework.security.oauth2.core.OAuth2AuthorizationException
import org.springframework.security.oauth2.core.OAuth2Error
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.web.client.ResourceAccessException

@WebMvcTest(GoogleContactsConnectionController::class)
@WithAppSecurity
@Import(InMemoryGoogleAccountStoreConfig::class)
@EnableConfigurationProperties(GoogleContactsProperties::class)
@TestPropertySource(properties = ["ramonage.google-contacts.account=ramonage@example.com"])
@RecordApplicationEvents
class GoogleContactsConnectionControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired accounts: GoogleAccountStore,
) {
    @MockkBean
    private lateinit var google: GoogleOAuth

    @Autowired
    private lateinit var events: ApplicationEvents

    private val accounts = accounts as InMemoryGoogleAccountStore

    // The same browser session from the start of the consent to the return from Google.
    private var browser = MockHttpSession()

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    private val authorization =
        OAuth2AuthorizationRequest
            .authorizationCode()
            .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
            .clientId("test-client-id")
            .redirectUri("http://localhost/oauth2/google-contacts/callback")
            .state("state-1")
            .build()

    @BeforeEach
    fun startTheConsent() {
        accounts.account = null
        every { google.authorizationRequest(any()) } returns authorization
        mockMvc
            .get("/oauth2/google-contacts") {
                with(admin)
                session = browser
            }.andExpect {
                status { isFound() }
                header { string("Location", authorization.authorizationRequestUri) }
            }
    }

    private fun comeBack(
        code: String? = "code-1",
        state: String? = "state-1",
    ) = mockMvc.get("/oauth2/google-contacts/callback") {
        with(admin)
        session = browser
        code?.let { param("code", it) }
        state?.let { param("state", it) }
    }

    @Test
    fun `connects the configured account`() {
        every { google.exchange(authorization, "code-1") } returns
            GoogleGrant("ramonage@example.com", "1//refresh-token", contactsGranted = true)

        comeBack().andExpect {
            status { isFound() }
            header { string("Location", "/") }
        }

        assertEquals("1//refresh-token", accounts.find()?.refreshToken)
        assertEquals("admin@example.com", accounts.find()?.connectedBy)
        assertEquals(
            listOf(GoogleContactsConnected("admin@example.com")),
            events.stream(GoogleContactsConnected::class.java).toList(),
        )
    }

    @Test
    fun `refuses another account`() {
        every { google.exchange(any(), any()) } returns
            GoogleGrant("camille+perso@example.com", "1//refresh-token", contactsGranted = true)

        comeBack().andExpect {
            header { string("Location", "/historique?connexion=autre-compte&compte=camille%2Bperso%40example.com") }
        }

        assertNull(accounts.find())
        assertEquals(0, events.stream(GoogleContactsConnected::class.java).count())
    }

    @Test
    fun `refuses an account without the access to its contacts, an unverified one or no refresh token`() {
        listOf(
            GoogleGrant("ramonage@example.com", "1//refresh-token", contactsGranted = false),
            GoogleGrant(null, "1//refresh-token", contactsGranted = true),
            GoogleGrant("ramonage@example.com", null, contactsGranted = true),
        ).forEach { grant ->
            startTheConsent()
            every { google.exchange(any(), any()) } returns grant

            comeBack().andExpect { header { string("Location", "/historique?connexion=echec") } }
        }

        assertNull(accounts.find())
    }

    @Test
    fun `signs out the configured account that did not grant every permission at its sign-in`() {
        listOf<GoogleGrant?>(
            GoogleGrant("ramonage@example.com", "1//refresh-token", contactsGranted = false),
            GoogleGrant("camille@example.com", "1//refresh-token", contactsGranted = true),
            null,
        ).forEach { grant ->
            startTheConsent()
            browser.setAttribute(ContactsConsentAtSignIn.PENDING_ATTRIBUTE, "ramonage@example.com")
            every { google.exchange(any(), any()) } returns (grant ?: GoogleGrant(null, null, false))

            comeBack(code = if (grant == null) null else "code-1").andExpect {
                header { string("Location", "/connexion?erreur=autorisations&compte=ramonage%40example.com") }
            }

            assertTrue(browser.isInvalid)
            browser = MockHttpSession()
        }
        assertNull(accounts.find())
    }

    @Test
    fun `opens the app for the configured account that granted every permission at its sign-in`() {
        browser.setAttribute(ContactsConsentAtSignIn.PENDING_ATTRIBUTE, "ramonage@example.com")
        every { google.exchange(authorization, "code-1") } returns
            GoogleGrant("ramonage@example.com", "1//refresh-token", contactsGranted = true)

        comeBack().andExpect { header { string("Location", "/") } }

        assertNull(browser.getAttribute(ContactsConsentAtSignIn.PENDING_ATTRIBUTE))
        assertEquals("1//refresh-token", accounts.find()?.refreshToken)
    }

    @Test
    fun `fails when the consent was refused at Google`() {
        comeBack(code = null).andExpect { header { string("Location", "/historique?connexion=echec") } }
    }

    @Test
    fun `fails when the state is not the one sent`() {
        comeBack(state = "forged").andExpect { header { string("Location", "/historique?connexion=echec") } }
    }

    @Test
    fun `accepts the answer of Google only once`() {
        every { google.exchange(any(), any()) } returns
            GoogleGrant("ramonage@example.com", "1//refresh-token", contactsGranted = true)
        comeBack()
        accounts.account = null

        comeBack().andExpect { header { string("Location", "/historique?connexion=echec") } }

        assertNull(accounts.find())
    }

    @Test
    fun `fails when Google refuses the code or does not answer`() {
        every { google.exchange(any(), any()) } throws OAuth2AuthorizationException(OAuth2Error("invalid_grant"))
        comeBack().andExpect { header { string("Location", "/historique?connexion=echec") } }

        startTheConsent()
        every { google.exchange(any(), any()) } throws ResourceAccessException("timeout")
        comeBack().andExpect { header { string("Location", "/historique?connexion=echec") } }
    }

    @Test
    fun `is closed to anybody who is not signed in`() {
        mockMvc.get("/oauth2/google-contacts").andExpect { status { isUnauthorized() } }
    }
}
