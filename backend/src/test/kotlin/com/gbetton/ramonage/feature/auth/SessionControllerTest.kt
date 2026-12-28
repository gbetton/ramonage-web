package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.testing.withXsrfToken
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.mock.web.MockHttpSession
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import java.util.UUID

@WebMvcTest(SessionController::class)
@WithAppSecurity
class SessionControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val publicSite: SwitchedPublicSite,
    @Autowired private val customerAccounts: SwitchedCustomerAccounts,
    @Autowired private val customerAccountHolders: SwitchedCustomerAccountHolders,
) {
    private val admin =
        oidcLogin().idToken {
            it.claim("email", "admin@example.com")
            it.claim("name", "Alex Bernard")
        }
    private val customer =
        authentication(
            UsernamePasswordAuthenticationToken.authenticated(SignedInCustomer(UUID.randomUUID()), null, emptyList()),
        )

    @Test
    fun `tells a visitor that nobody is signed in, without opening a session`() {
        mockMvc.get("/api/session").andExpect {
            status { isOk() }
            jsonPath("$.signedInAs") { value("nobody") }
            cookie { doesNotExist("XSRF-TOKEN") }
            match { assertNull(it.request.getSession(false)) }
        }
    }

    @Test
    fun `tells whether an administrator or a customer is signed in`() {
        mockMvc.get("/api/session") { with(admin) }.andExpect { jsonPath("$.signedInAs") { value("administrator") } }
        mockMvc.get("/api/session") { with(customer) }.andExpect { jsonPath("$.signedInAs") { value("customer") } }
    }

    @Test
    fun `tells whether the public site is open`() {
        mockMvc.get("/api/session").andExpect { jsonPath("$.publicSiteOpen") { value(true) } }

        publicSite.whileClosed {
            mockMvc.get("/api/session").andExpect {
                status { isOk() }
                jsonPath("$.publicSiteOpen") { value(false) }
            }
        }
    }

    @Test
    fun `tells whether the customer account is open`() {
        mockMvc.get("/api/session").andExpect { jsonPath("$.customerAccountOpen") { value(true) } }

        customerAccounts.whileClosed {
            mockMvc.get("/api/session").andExpect { jsonPath("$.customerAccountOpen") { value(false) } }
        }
    }

    @Test
    fun `signs out a customer once the customer account is closed`() = assertSignedOut(customerAccounts)

    @Test
    fun `signs out a customer whose own account is gone`() = assertSignedOut(customerAccountHolders)

    private fun assertSignedOut(closed: SwitchedOpening) {
        val session = MockHttpSession()
        mockMvc
            .get("/api/session") {
                with(customer)
                this.session = session
            }.andExpect { jsonPath("$.signedInAs") { value("customer") } }

        closed.whileClosed {
            mockMvc
                .get("/api/customer-space/me") {
                    with(customer)
                    this.session = session
                }.andExpect { status { isUnauthorized() } }
        }

        assertTrue(session.isInvalid)
    }

    @Test
    fun `keeps an administrator signed in once the customer account is closed`() {
        customerAccounts.whileClosed {
            mockMvc.get("/api/me") { with(admin) }.andExpect { status { isOk() } }
        }
    }

    @Test
    fun `answers 401 when nobody is signed in`() {
        mockMvc.get("/api/me").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `returns the signed-in administrator`() {
        mockMvc.get("/api/me") { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.email") { value("admin@example.com") }
            jsonPath("$.name") { value("Alex Bernard") }
        }
    }

    @Test
    fun `answers 403 to a signed-in customer, who can only sign out`() {
        mockMvc.get("/api/me") { with(customer) }.andExpect { status { isForbidden() } }
        mockMvc
            .delete("/api/customers/${UUID.randomUUID()}") {
                with(customer)
                withXsrfToken(mockMvc)
            }.andExpect { status { isForbidden() } }
        // With the same token: the refusal above is not about it.
        mockMvc
            .post("/api/logout") {
                with(customer)
                withXsrfToken(mockMvc)
            }.andExpect { status { isNoContent() } }
    }

    @Test
    fun `gives the front end the token to send back on changes`() {
        mockMvc.get("/api/me") { with(admin) }.andExpect { cookie { exists("XSRF-TOKEN") } }
    }

    @Test
    fun `refuses to sign out without the token`() {
        mockMvc.post("/api/logout") { with(admin) }.andExpect { status { isForbidden() } }
    }

    @Test
    fun `signs out with the token`() {
        mockMvc
            .post("/api/logout") {
                with(admin)
                // Like the front end. The csrf() helper of Spring Security is not used: it replaces the token store
                // of the context for the following tests.
                withXsrfToken(mockMvc)
            }.andExpect { status { isNoContent() } }
    }

    @Test
    fun `starts the sign-in at Google, which asks which account to use`() {
        mockMvc.get("/oauth2/authorization/google").andExpect {
            status { is3xxRedirection() }
            redirectedUrlPattern("https://accounts.google.com/**")
            header { string("Location", org.hamcrest.Matchers.containsString("prompt=select_account")) }
        }
    }

    @Test
    fun `does not offer any other way to sign in`() {
        mockMvc.get("/login").andExpect { status { isUnauthorized() } }
        mockMvc
            .post("/login") {
                withXsrfToken(mockMvc)
                param("username", "admin@example.com")
                param("password", "secret")
            }.andExpect { status { isUnauthorized() } }
    }
}
