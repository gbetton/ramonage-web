package com.gbetton.ramonage.feature.phone

import com.gbetton.ramonage.feature.auth.SignedInCustomer
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.testing.json
import com.ninjasquad.springmockk.MockkBean
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.request.RequestPostProcessor
import java.util.UUID

@WebMvcTest(PhoneController::class)
@WithAppSecurity
@ExtendWith(OutputCaptureExtension::class)
class PhoneControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockkBean(relaxUnitFun = true)
    private lateinit var phones: PhoneStore

    // The primary administrator (see WithAppSecurity), as Google may write the address.
    private val admin = oidcLogin().idToken { it.claim("email", "Admin@Example.com") }
    private val customer =
        authentication(
            UsernamePasswordAuthenticationToken.authenticated(SignedInCustomer(UUID.randomUUID()), null, emptyList()),
        )

    private fun send(
        path: String,
        login: RequestPostProcessor = admin,
        body: String = """{"installationId": "$PHONE"}""",
    ) = mockMvc.post(path) { json(mockMvc, login, body) }

    @Test
    fun `registers and removes the phone of the signed-in administrator`() {
        send(REGISTER).andExpect { status { isNoContent() } }
        verify(exactly = 1) { phones.register(PHONE, "admin@example.com") }

        send(REMOVE).andExpect { status { isNoContent() } }
        verify(exactly = 1) { phones.remove(PHONE, "admin@example.com") }
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "not an id", "é"])
    fun `refuses an installation ID that is not valid, without logging it`(
        id: String,
        output: CapturedOutput,
    ) {
        send(REGISTER, body = """{"installationId": "$id"}""").andExpect { status { isBadRequest() } }
        send(REGISTER, body = """{"installationId": "${"a".repeat(101)}"}""").andExpect { status { isBadRequest() } }

        verify(exactly = 0) { phones.register(any(), any()) }
        assertFalse(output.all.contains("not an id"))
        assertFalse(output.all.contains("aaaaa"))
    }

    @ParameterizedTest
    @ValueSource(strings = [REGISTER, REMOVE])
    fun `is only for the administrators`(path: String) {
        send(path, anonymous()).andExpect { status { isUnauthorized() } }
        send(path, customer).andExpect { status { isForbidden() } }

        verify(exactly = 0) { phones.register(any(), any()) }
        verify(exactly = 0) { phones.remove(any(), any()) }
    }

    private companion object {
        const val REGISTER = "/api/phones"
        const val REMOVE = "/api/phones/removal"
        const val PHONE = "cX9_made-up-phone-1234"
    }
}
