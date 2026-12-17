package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.history.InMemoryChangeLogConfig
import org.hamcrest.Matchers.contains
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get

// Each test starts from an empty list of customers: the in-memory store is part of the context.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@WebMvcTest(CustomerPageController::class)
@WithAppSecurity
@Import(CustomerBook::class, CustomerControllerTest.InMemoryCustomerStoreConfig::class, InMemoryChangeLogConfig::class)
class CustomerPageControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val customers: CustomerBook,
) {
    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    private fun add(vararg lastNames: String) =
        lastNames.forEach { name ->
            customers.create(
                CustomerInput(
                    firstName = "Camille",
                    lastName = name,
                    phone = "06 12 34 56 78",
                    email = null,
                    address = "12 Rue des Lilas 74000 Annecy",
                    notes = null,
                    inserts = setOf(Insert.WOOD),
                    fluePipe = true,
                    heatingSystems = setOf(HeatingSystem.WOOD_STOVE),
                ),
                "admin@example.com",
            )
        }

    @Test
    fun `gives ten customers a page, the first page by default, with how many there are`() {
        add(*Array(12) { "Client%02d".format(it) })

        mockMvc.get("/api/customers/page") { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.customers.length()") { value(10) }
            jsonPath("$.customers[0].lastName") { value("Client00") }
            jsonPath("$.total") { value(12) }
            jsonPath("$.pageSize") { value(10) }
        }
        mockMvc.get("/api/customers/page?page=2") { with(admin) }.andExpect {
            jsonPath("$.customers[*].lastName") { value(contains("Client10", "Client11")) }
        }
    }

    @Test
    fun `gives only the customers that match the search, every one when it is blank`() {
        add("Durand", "Lefèvre", "Martin")

        mockMvc.get("/api/customers/page?search=lefevre") { with(admin) }.andExpect {
            jsonPath("$.customers[*].lastName") { value(contains("Lefèvre")) }
            jsonPath("$.total") { value(1) }
        }
        mockMvc
            .get("/api/customers/page") {
                with(admin)
                param("search", "  ")
            }.andExpect {
                jsonPath("$.total") { value(3) }
            }
    }

    @Test
    fun `refuses a page before the first`() {
        mockMvc.get("/api/customers/page?page=0") { with(admin) }.andExpect { status { isBadRequest() } }
    }

    @Test
    fun `gives an empty page past the last one, even the last page there can be`() {
        add("Durand")

        mockMvc.get("/api/customers/page?page=${Int.MAX_VALUE}") { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.customers.length()") { value(0) }
            jsonPath("$.total") { value(1) }
        }
    }

    @Test
    fun `refuses a search longer than 200 characters`() {
        mockMvc
            .get("/api/customers/page") {
                with(admin)
                param("search", "a".repeat(201))
            }.andExpect { status { isBadRequest() } }
    }

    @Test
    fun `is closed to anybody who is not signed in`() {
        mockMvc.get("/api/customers/page").andExpect { status { isUnauthorized() } }
    }
}
