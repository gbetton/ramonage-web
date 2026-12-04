package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.web.servlet.MockHttpServletRequestDsl
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import java.util.UUID

// Each test starts from an empty list of customers: the in-memory store is part of the context.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@WebMvcTest(CustomerController::class)
@WithAppSecurity
@Import(CustomerBook::class, CustomerControllerTest.InMemoryCustomerStoreConfig::class)
class CustomerControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val customers: CustomerBook,
) {
    @TestConfiguration
    class InMemoryCustomerStoreConfig {
        @Bean
        fun customerStore(): CustomerStore = InMemoryCustomerStore()
    }

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    private val camille =
        CustomerInput("Camille", "Durand", "06 12 34 56 78", null, "12 Rue des Lilas 74000 Annecy", null)

    // Like the front end: read the XSRF-TOKEN cookie, then send it back in the X-XSRF-TOKEN header.
    private fun MockHttpServletRequestDsl.withXsrfToken() {
        val token =
            checkNotNull(
                mockMvc
                    .get("/api/instance")
                    .andReturn()
                    .response
                    .getCookie("XSRF-TOKEN"),
            )
        cookie(token)
        header("X-XSRF-TOKEN", token.value)
    }

    private fun MockHttpServletRequestDsl.json(body: String) {
        with(admin)
        withXsrfToken()
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    @Test
    fun `lists the customers`() {
        customers.create(camille.copy(email = "camille.durand@example.com", notes = "Chien."), "admin@example.com")
        customers.create(camille.copy(firstName = null, lastName = "Martin"), "admin@example.com")

        mockMvc.get("/api/customers") { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(2) }
            jsonPath("$[0].id") { exists() }
            jsonPath("$[0].firstName") { value("Camille") }
            jsonPath("$[0].lastName") { value("Durand") }
            jsonPath("$[0].phone") { value("06 12 34 56 78") }
            jsonPath("$[0].email") { value("camille.durand@example.com") }
            jsonPath("$[0].address") { value("12 Rue des Lilas 74000 Annecy") }
            jsonPath("$[0].notes") { value("Chien.") }
            jsonPath("$[0].createdAt") { exists() }
            jsonPath("$[1].lastName") { value("Martin") }
            jsonPath("$[1].firstName") { doesNotExist() }
        }
    }

    @Test
    fun `adds a customer`() {
        mockMvc
            .post("/api/customers") {
                json(
                    """
                    {"firstName": "Camille", "lastName": "Durand", "phone": "+33 6 12 34 56 78",
                     "email": "camille.durand@example.com", "address": "12 Rue des Lilas 74000 Annecy"}
                    """.trimIndent(),
                )
            }.andExpect {
                status { isCreated() }
                jsonPath("$.phone") { value("+33 6 12 34 56 78") }
                jsonPath("$.email") { value("camille.durand@example.com") }
            }
        check(
            customers
                .list()
                .single()
                .fields.lastName == "Durand",
        )
    }

    @Test
    fun `refuses missing or invalid details`() {
        listOf(
            """{"lastName": "Durand", "phone": "06 12 34 56", "address": "Annecy"}""",
            """{"lastName": "Durand", "phone": "0612345678", "address": "Annecy"}""",
            """{"lastName": "Durand", "phone": "06 12 34 56 78", "address": " "}""",
            """{"lastName": "", "phone": "06 12 34 56 78", "address": "Annecy"}""",
            """{"phone": "06 12 34 56 78", "address": "Annecy"}""",
            """{"lastName": "Durand", "phone": "06 12 34 56 78", "address": "Annecy", "email": "durand"}""",
            """{"lastName": "Durand", "phone": "06 12 34 56 78", "address": "Annecy", "email": "Durand@example.com"}""",
        ).forEach { body ->
            mockMvc.post("/api/customers") { json(body) }.andExpect { status { isBadRequest() } }
        }
        check(customers.list().isEmpty())
    }

    @Test
    fun `changes the details of a customer`() {
        val stored = customers.create(camille, "admin@example.com")

        mockMvc
            .put("/api/customers/{id}", stored.id) {
                json("""{"lastName": "Durand", "phone": "04 50 11 22 33", "address": "Annecy", "notes": "Chien."}""")
            }.andExpect {
                status { isOk() }
                jsonPath("$.id") { value(stored.id.toString()) }
                jsonPath("$.phone") { value("04 50 11 22 33") }
                jsonPath("$.firstName") { doesNotExist() }
                jsonPath("$.notes") { value("Chien.") }
            }
    }

    @Test
    fun `deletes a customer`() {
        val stored = customers.create(camille, "admin@example.com")

        mockMvc
            .delete("/api/customers/{id}", stored.id) {
                with(admin)
                withXsrfToken()
            }.andExpect { status { isNoContent() } }
        check(customers.list().isEmpty())
    }

    @Test
    fun `tells when there is no such customer`() {
        mockMvc
            .put("/api/customers/{id}", UUID.randomUUID()) {
                json("""{"lastName": "Durand", "phone": "06 12 34 56 78", "address": "Annecy"}""")
            }.andExpect { status { isNotFound() } }
        mockMvc
            .delete("/api/customers/{id}", UUID.randomUUID()) {
                with(admin)
                withXsrfToken()
            }.andExpect { status { isNotFound() } }
    }

    @Test
    fun `is closed to anybody who is not signed in`() {
        mockMvc.get("/api/customers").andExpect { status { isUnauthorized() } }
        mockMvc
            .post("/api/customers") {
                withXsrfToken()
                contentType = MediaType.APPLICATION_JSON
                content = """{"lastName": "Durand", "phone": "06 12 34 56 78", "address": "Annecy"}"""
            }.andExpect { status { isUnauthorized() } }
        check(customers.list().isEmpty())
    }
}
