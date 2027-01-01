package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.feature.auth.CustomerSessions
import com.gbetton.ramonage.feature.auth.SignedInCustomer
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.customer.CustomerAppointmentPlannedException
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.ninjasquad.springmockk.MockkBean
import io.mockk.Called
import io.mockk.every
import io.mockk.verify
import io.mockk.verifyOrder
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import java.util.UUID

@WebMvcTest(SpaceDeletionController::class)
@WithAppSecurity
class SpaceDeletionControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockkBean(relaxUnitFun = true)
    private lateinit var customers: CustomerBook

    @MockkBean(relaxUnitFun = true)
    private lateinit var sessions: CustomerSessions

    private val camille = UUID.randomUUID()
    private val signedIn =
        authentication(
            UsernamePasswordAuthenticationToken.authenticated(SignedInCustomer(camille), null, emptyList()),
        )
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    @Test
    fun `deletes the signed-in customer as their own doing, then signs them out everywhere`() {
        mockMvc
            .delete("/api/customer-space/account") {
                with(signedIn)
                with(csrf())
            }.andExpect { status { isNoContent() } }

        verifyOrder {
            customers.delete(camille, Author.Customer)
            sessions.close(camille)
        }
    }

    @Test
    fun `keeps the customer signed in when an appointment is planned`() {
        every { customers.delete(camille, Author.Customer) } throws CustomerAppointmentPlannedException(camille)

        mockMvc
            .delete("/api/customer-space/account") {
                with(signedIn)
                with(csrf())
            }.andExpect { status { isConflict() } }

        verify { sessions wasNot Called }
    }

    @Test
    fun `deletes nobody for anybody else, nor for a request made by another site`() {
        mockMvc.delete("/api/customer-space/account") { with(csrf()) }.andExpect { status { isUnauthorized() } }
        mockMvc
            .delete("/api/customer-space/account") {
                with(admin)
                with(csrf())
            }.andExpect { status { isForbidden() } }
        mockMvc.delete("/api/customer-space/account") { with(signedIn) }.andExpect { status { isForbidden() } }

        verify { customers wasNot Called }
        verify { sessions wasNot Called }
    }
}
