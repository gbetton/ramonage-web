package com.gbetton.ramonage.feature.customeraccount

import com.gbetton.ramonage.feature.auth.ClientLimitFilter
import com.gbetton.ramonage.feature.auth.CustomerSessions
import com.gbetton.ramonage.feature.auth.SignedInCustomer
import com.gbetton.ramonage.feature.auth.SwitchedCustomerAccounts
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.testing.withXsrfToken
import com.gbetton.ramonage.testing.xsrfToken
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.http.MediaType
import org.springframework.security.core.context.SecurityContext
import org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import java.util.UUID

/** Each test asks from its own network address and for its own e-mail address, as the counts outlast a test. */
@WebMvcTest(CustomerSignInController::class)
@WithAppSecurity
@ExtendWith(OutputCaptureExtension::class)
class CustomerSignInControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val customerAccounts: SwitchedCustomerAccounts,
) {
    @MockkBean(relaxed = true)
    private lateinit var requests: CustomerLinkRequests

    @MockkBean
    private lateinit var passwords: CustomerPasswords

    @MockkBean
    private lateinit var signIn: CustomerSignIn

    @MockkBean(relaxed = true)
    private lateinit var sessions: CustomerSessions

    private fun signInWith(
        password: String,
        email: String = "camille@example.com",
        address: String = "203.0.113.${nextAddress++}",
    ) = mockMvc.post("/api/customer-sign-in") {
        withXsrfToken(mockMvc)
        header("X-Forwarded-For", address)
        contentType = MediaType.APPLICATION_JSON
        content = """{"email": "$email", "password": "$password"}"""
    }

    private fun askForLink(
        email: String,
        address: String = "203.0.113.${nextAddress++}",
    ) = mockMvc.post("/api/customer-sign-in/link") {
        withXsrfToken(mockMvc)
        header("X-Forwarded-For", address)
        contentType = MediaType.APPLICATION_JSON
        content = """{"email": "$email"}"""
    }

    private fun choose(password: String) =
        mockMvc.post("/api/customer-sign-in/password") {
            withXsrfToken(mockMvc)
            contentType = MediaType.APPLICATION_JSON
            content = """{"token": "made-up", "password": "$password"}"""
        }

    private fun saved(email: String) = CustomerPasswords.Outcome.Saved(LinkOwner(UUID.randomUUID(), email))

    @Test
    fun `opens the session of the customer who signs in, under a new id, until they sign out`() {
        val customerId = UUID.randomUUID()
        every { signIn.check("camille@example.com", "Ramonage7") } returns customerId
        val token = mockMvc.xsrfToken()
        val idBefore = token.session.id

        mockMvc
            .post("/api/customer-sign-in") {
                withXsrfToken(token)
                contentType = MediaType.APPLICATION_JSON
                content = """{"email": "camille@example.com", "password": "Ramonage7"}"""
            }.andExpect {
                status { isNoContent() }
                content { string("") }
            }

        assertNotEquals(idBefore, token.session.id)
        val context = token.session.getAttribute(SPRING_SECURITY_CONTEXT_KEY) as SecurityContext
        assertEquals(SignedInCustomer(customerId), context.authentication?.principal)
        mockMvc.post("/api/logout") { withXsrfToken(token) }.andExpect { status { isNoContent() } }
        assertTrue(token.session.isInvalid)
    }

    @Test
    fun `signs nobody in with a wrong address or password, and logs neither`(output: CapturedOutput) {
        every { signIn.check(any(), any()) } returns null

        val session =
            signInWith("secret")
                .andExpect {
                    status { isUnauthorized() }
                    content { string("") }
                }.andReturn()
                .request
                .getSession(false)

        assertNull(session?.getAttribute(SPRING_SECURITY_CONTEXT_KEY))
        assertTrue(output.all.contains("Refused the sign-in of a customer"))
        assertFalse(output.all.contains("secret") || output.all.contains("camille@example.com"))
    }

    @Test
    fun `answers 429 beyond the attempts for the same address, from anywhere, without checking the password`() {
        every { signIn.check(any(), any()) } returns null
        repeat(CustomerSignInController.MAX_SIGN_INS) {
            signInWith("made-up", "louis@example.com").andExpect { status { isUnauthorized() } }
        }

        signInWith("Ramonage7", " Louis@Example.com").andExpect {
            status { isTooManyRequests() }
            content { string("") }
        }

        verify(exactly = CustomerSignInController.MAX_SIGN_INS) { signIn.check(any(), any()) }
        signInWith("made-up", "alice@example.com").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `lets the customer sign in again once they chose a new password, and nobody else`() {
        every { signIn.check(any(), any()) } returns null
        every { passwords.choose(any(), "secret") } returns CustomerPasswords.Outcome.InvalidPassword
        every { passwords.choose(any(), "Ramonage7") } returns saved("jeanne@example.com")
        for (email in listOf("jeanne@example.com", "marc@example.com")) {
            repeat(CustomerSignInController.MAX_SIGN_INS) { signInWith("made-up", email) }
        }

        choose("secret").andExpect { status { isBadRequest() } }
        signInWith("Ramonage7", "jeanne@example.com").andExpect { status { isTooManyRequests() } }
        choose("Ramonage7").andExpect { status { isNoContent() } }

        signInWith("made-up", "jeanne@example.com").andExpect { status { isUnauthorized() } }
        signInWith("made-up", "marc@example.com").andExpect { status { isTooManyRequests() } }
    }

    @Test
    fun `answers 429 beyond the attempts of the same client, for any address, without checking the password`() {
        every { signIn.check(any(), any()) } returns null
        repeat(ClientLimitFilter.MAX_CUSTOMER_SIGN_INS) {
            signInWith("made-up", "robot$it@example.com", "198.51.100.2").andExpect { status { isUnauthorized() } }
        }

        signInWith("made-up", "robot@example.com", "198.51.100.2").andExpect { status { isTooManyRequests() } }

        verify(exactly = 0) { signIn.check("robot@example.com", any()) }
    }

    @Test
    fun `asks for a link, for the address in its stored form`() {
        askForLink(" Camille@Example.com ").andExpect {
            status { isNoContent() }
            content { string("") }
        }

        verify(exactly = 1) { requests.add("camille@example.com", forgotten = false) }
    }

    @Test
    fun `asks for a link to replace a forgotten password`() {
        mockMvc
            .post("/api/customer-sign-in/link") {
                withXsrfToken(mockMvc)
                contentType = MediaType.APPLICATION_JSON
                content = """{"email": "nina@example.com", "forgotten": true}"""
            }.andExpect { status { isNoContent() } }

        verify(exactly = 1) { requests.add("nina@example.com", forgotten = true) }
    }

    @Test
    fun `refuses what is not an address, without logging it`(output: CapturedOutput) {
        for (email in listOf("", "secret-name", "${"secret-name".repeat(30)}@example.com")) {
            askForLink(email).andExpect { status { isBadRequest() } }
        }

        verify(exactly = 0) { requests.add(any(), any()) }
        assertFalse(output.all.contains("secret-name"))
    }

    @Test
    fun `answers 429 once the same address asked for too many links, from anywhere`() {
        repeat(CustomerSignInController.MAX_LINKS) {
            askForLink("paul@example.com").andExpect { status { isNoContent() } }
        }

        askForLink("Paul@example.com").andExpect { status { isTooManyRequests() } }

        verify(exactly = CustomerSignInController.MAX_LINKS) { requests.add("paul@example.com", any()) }
        askForLink("anna@example.com").andExpect { status { isNoContent() } }
    }

    @Test
    fun `answers 429 once the same client asked for too many links, for any address`() {
        repeat(ClientLimitFilter.MAX_CUSTOMER_LINKS) {
            askForLink("client$it@example.com", "198.51.100.1").andExpect { status { isNoContent() } }
        }

        askForLink("client@example.com", "198.51.100.1").andExpect { status { isTooManyRequests() } }
        verify(exactly = 0) { requests.add("client@example.com", any()) }
    }

    @Test
    fun `tells whether the password is saved, refused, or the link not valid, and never logs it`(
        output: CapturedOutput,
    ) {
        val customerId = UUID.randomUUID()
        every { passwords.choose(match { it.value == "made-up" }, "Ramonage7") } returns
            CustomerPasswords.Outcome.Saved(LinkOwner(customerId, "camille@example.com"))
        every { passwords.choose(any(), "secret") } returns CustomerPasswords.Outcome.InvalidPassword
        every { passwords.choose(any(), "Expired-secret") } returns CustomerPasswords.Outcome.InvalidLink

        choose("Ramonage7").andExpect { status { isNoContent() } }
        choose("secret").andExpect { status { isBadRequest() } }
        choose("Expired-secret").andExpect { status { isGone() } }

        verify(exactly = 1) { sessions.close(any()) }
        verify(exactly = 1) { sessions.close(customerId) }
        assertFalse(output.all.contains("secret"))
    }

    @Test
    fun `does nothing without the XSRF token, nor while the customer accounts are closed`() {
        mockMvc
            .post("/api/customer-sign-in/link") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"email": "lea@example.com"}"""
            }.andExpect { status { isForbidden() } }
        customerAccounts.whileClosed {
            askForLink("lea@example.com").andExpect { status { isUnauthorized() } }
            choose("Ramonage7").andExpect { status { isUnauthorized() } }
            signInWith("Ramonage7").andExpect { status { isUnauthorized() } }
        }

        verify(exactly = 0) { requests.add("lea@example.com", any()) }
        verify(exactly = 0) { passwords.choose(any(), any()) }
        verify(exactly = 0) { signIn.check(any(), any()) }
    }

    private companion object {
        var nextAddress = 1
    }
}
