package com.gbetton.ramonage.feature.customeraccount

import com.gbetton.ramonage.feature.auth.ClientLimitFilter
import com.gbetton.ramonage.feature.auth.SwitchedCustomerAccounts
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.testing.withXsrfToken
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post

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

    @Test
    fun `asks for a link, for the address in its stored form`() {
        askForLink(" Camille@Example.com ").andExpect {
            status { isNoContent() }
            content { string("") }
        }

        verify(exactly = 1) { requests.add("camille@example.com") }
    }

    @Test
    fun `refuses what is not an address, without logging it`(output: CapturedOutput) {
        for (email in listOf("", "secret-name", "${"secret-name".repeat(30)}@example.com")) {
            askForLink(email).andExpect { status { isBadRequest() } }
        }

        verify(exactly = 0) { requests.add(any()) }
        assertFalse(output.all.contains("secret-name"))
    }

    @Test
    fun `answers 429 once the same address asked for too many links, from anywhere`() {
        repeat(CustomerSignInController.MAX_LINKS) {
            askForLink("paul@example.com").andExpect { status { isNoContent() } }
        }

        askForLink("Paul@example.com").andExpect { status { isTooManyRequests() } }

        verify(exactly = CustomerSignInController.MAX_LINKS) { requests.add("paul@example.com") }
        askForLink("anna@example.com").andExpect { status { isNoContent() } }
    }

    @Test
    fun `answers 429 once the same client asked for too many links, for any address`() {
        repeat(ClientLimitFilter.MAX_CUSTOMER_LINKS) {
            askForLink("client$it@example.com", "198.51.100.1").andExpect { status { isNoContent() } }
        }

        askForLink("client@example.com", "198.51.100.1").andExpect { status { isTooManyRequests() } }
        verify(exactly = 0) { requests.add("client@example.com") }
    }

    @Test
    fun `tells whether the password is saved, refused, or the link not valid, and never logs it`(
        output: CapturedOutput,
    ) {
        every { passwords.choose(match { it.value == "made-up" }, "Ramonage7") } returns CustomerPasswords.Outcome.SAVED
        every { passwords.choose(any(), "secret") } returns CustomerPasswords.Outcome.INVALID_PASSWORD
        every { passwords.choose(any(), "Expired-secret") } returns CustomerPasswords.Outcome.INVALID_LINK

        choose("Ramonage7").andExpect { status { isNoContent() } }
        choose("secret").andExpect { status { isBadRequest() } }
        choose("Expired-secret").andExpect { status { isGone() } }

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
        }

        verify(exactly = 0) { requests.add("lea@example.com") }
        verify(exactly = 0) { passwords.choose(any(), any()) }
    }

    private companion object {
        var nextAddress = 1
    }
}
