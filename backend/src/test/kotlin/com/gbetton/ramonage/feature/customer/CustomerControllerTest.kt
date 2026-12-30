package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.appointment.AppointmentStore
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.history.InMemoryChangeLogConfig
import com.gbetton.ramonage.testing.json
import com.gbetton.ramonage.testing.withXsrfToken
import org.hamcrest.Matchers.contains
import org.hamcrest.Matchers.hasKey
import org.hamcrest.Matchers.not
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
import java.time.Instant
import java.util.UUID

// Each test starts from an empty list of customers: the in-memory store is part of the context.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@WebMvcTest(CustomerController::class)
@WithAppSecurity
@Import(
    CustomerBook::class,
    CustomerConflicts::class,
    CustomerControllerTest.InMemoryCustomerStoreConfig::class,
    InMemoryChangeLogConfig::class,
)
class CustomerControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val customers: CustomerBook,
    @Autowired private val appointments: AppointmentStore,
) {
    @TestConfiguration
    class InMemoryCustomerStoreConfig {
        @Bean
        fun customerStore(): CustomerStore = InMemoryCustomerStore()

        @Bean
        fun appointmentStore(): AppointmentStore = noAppointments()
    }

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    private val camille =
        CustomerInput(
            firstName = "Camille",
            lastName = "Durand",
            phone = "06 12 34 56 78",
            email = null,
            address = "12 Rue des Lilas 74000 Annecy",
            notes = null,
            inserts = setOf(Insert.WOOD, Insert.GAS),
            fluePipe = true,
            heatingSystems = setOf(HeatingSystem.CESA, HeatingSystem.WOOD_STOVE),
        )

    // The appliances of a valid customer, in a JSON body.
    private val appliances = """"inserts": ["oil"], "fluePipe": false, "heatingSystems": ["oil-boiler"]"""

    @Test
    fun `reads every detail of a customer, leaving out the empty ones`() {
        val durand =
            customers.create(
                camille.copy(email = "camille.durand@example.com", notes = "Chien."),
                Author.Admin("admin@example.com"),
            )
        val martin =
            customers.create(
                camille.copy(firstName = null, lastName = "Martin", phone = anotherPhone()),
                Author.Admin("admin@example.com"),
            )

        mockMvc.get("/api/customers/{id}", durand.id) { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.id") { exists() }
            jsonPath("$.firstName") { value("Camille") }
            jsonPath("$.lastName") { value("Durand") }
            jsonPath("$.phone") { value("06 12 34 56 78") }
            jsonPath("$.email") { value("camille.durand@example.com") }
            jsonPath("$.address") { value("12 Rue des Lilas 74000 Annecy") }
            jsonPath("$.notes") { value("Chien.") }
            jsonPath("$.inserts") { value(contains("wood", "gas")) }
            jsonPath("$.fluePipe") { value(true) }
            jsonPath("$.heatingSystems") { value(contains("wood-stove", "cesa")) }
            jsonPath("$.createdAt") { exists() }
        }
        mockMvc.get("/api/customers/{id}", martin.id) { with(admin) }.andExpect {
            jsonPath("$.lastName") { value("Martin") }
            // Left out rather than null: doesNotExist() would also accept a null.
            jsonPath("$") { value(not(hasKey("firstName"))) }
        }
    }

    @Test
    fun `never gives every customer at once`() {
        customers.create(camille, Author.Admin("admin@example.com"))

        mockMvc.get("/api/customers") { with(admin) }.andExpect { status { isMethodNotAllowed() } }
    }

    @Test
    fun `adds a customer`() {
        mockMvc
            .post("/api/customers") {
                json(
                    mockMvc,
                    admin,
                    """
                    {"firstName": "Camille", "lastName": "Durand", "phone": "+33 6 12 34 56 78",
                     "email": "camille.durand@example.com", "address": "12 Rue des Lilas 74000 Annecy",
                     "inserts": ["wood", "oil"], "fluePipe": false, "heatingSystems": ["insert"]}
                    """.trimIndent(),
                )
            }.andExpect {
                status { isCreated() }
                jsonPath("$.phone") { value("+33 6 12 34 56 78") }
                jsonPath("$.email") { value("camille.durand@example.com") }
                jsonPath("$.inserts") { value(contains("wood", "oil")) }
                jsonPath("$.fluePipe") { value(false) }
                jsonPath("$.heatingSystems") { value(contains("insert")) }
            }
        check(
            customers
                .list()
                .single()
                .fields.lastName == "Durand",
        )
    }

    @Test
    fun `adds a customer without any insert or heating system`() {
        mockMvc
            .post("/api/customers") {
                json(
                    mockMvc,
                    admin,
                    """
                    {"lastName": "Durand", "phone": "06 12 34 56 78", "address": "Annecy",
                     "inserts": [], "fluePipe": false, "heatingSystems": []}
                    """.trimIndent(),
                )
            }.andExpect {
                status { isCreated() }
                jsonPath("$.inserts") { isEmpty() }
                jsonPath("$.heatingSystems") { isEmpty() }
            }
    }

    @Test
    fun `refuses missing or invalid details`() {
        // The name, phone and address of a valid customer, in a JSON body.
        val contact = """"lastName": "Durand", "phone": "06 12 34 56 78", "address": "Annecy""""
        listOf(
            """{"lastName": "Durand", "phone": "06 12 34 56", "address": "Annecy", $appliances}""",
            """{"lastName": "Durand", "phone": "0612345678", "address": "Annecy", $appliances}""",
            """{"lastName": "Durand", "phone": "06 12 34 56 78", "address": " ", $appliances}""",
            """{"lastName": "", "phone": "06 12 34 56 78", "address": "Annecy", $appliances}""",
            """{"phone": "06 12 34 56 78", "address": "Annecy", $appliances}""",
            """{$contact, "email": "durand", $appliances}""",
            """{$contact, "email": "Durand@example.com", $appliances}""",
            """{$contact, "fluePipe": true, "heatingSystems": ["insert"]}""",
            """{$contact, "inserts": ["gas"], "fluePipe": true}""",
            """{$contact, "inserts": ["gas"], "heatingSystems": ["insert"]}""",
            """{$contact, "inserts": ["coal"], "fluePipe": true, "heatingSystems": ["insert"]}""",
        ).forEach { body ->
            mockMvc.post("/api/customers") { json(mockMvc, admin, body) }.andExpect { status { isBadRequest() } }
        }
        check(customers.list().isEmpty())
    }

    @Test
    fun `changes the details of a customer`() {
        val stored = customers.create(camille, Author.Admin("admin@example.com"))

        mockMvc
            .put("/api/customers/{id}", stored.id) {
                json(
                    mockMvc,
                    admin,
                    """
                    {"lastName": "Durand", "phone": "04 50 11 22 33", "address": "Annecy", "notes": "Chien.",
                     "inserts": ["gas"], "fluePipe": true, "heatingSystems": ["range-cooker", "open-fireplace"]}
                    """.trimIndent(),
                )
            }.andExpect {
                status { isOk() }
                jsonPath("$.id") { value(stored.id.toString()) }
                jsonPath("$.phone") { value("04 50 11 22 33") }
                jsonPath("$.firstName") { doesNotExist() }
                jsonPath("$.notes") { value("Chien.") }
                jsonPath("$.inserts") { value(contains("gas")) }
                jsonPath("$.fluePipe") { value(true) }
                jsonPath("$.heatingSystems") { value(contains("open-fireplace", "range-cooker")) }
            }
    }

    @Test
    fun `refuses the phone number of another customer, in either form, and says whose it is`() {
        val durand = customers.create(camille, Author.Admin("admin@example.com"))
        val martin =
            customers.create(
                camille.copy(lastName = "Martin", phone = "06 98 76 54 32"),
                Author.Admin("admin@example.com"),
            )

        fun body(phone: String) = """{"lastName": "Martin", "phone": "$phone", "address": "Annecy", $appliances}"""
        for (used in listOf("06 12 34 56 78", "+33 6 12 34 56 78")) {
            listOf(
                mockMvc.post("/api/customers") { json(mockMvc, admin, body(used)) },
                mockMvc.put("/api/customers/{id}", martin.id) { json(mockMvc, admin, body(used)) },
            ).forEach { refused ->
                refused.andExpect {
                    status { isConflict() }
                    jsonPath("$.code") { value("phone_used") }
                    jsonPath("$.customer.id") { value(durand.id.toString()) }
                    jsonPath("$.customer.firstName") { value("Camille") }
                    jsonPath("$.customer.lastName") { value("Durand") }
                }
            }
        }
        check(customers.list().map { it.fields.phone } == listOf("06 12 34 56 78", "06 98 76 54 32"))
    }

    @Test
    fun `refuses another address while an appointment is planned, and says why`() {
        val stored = customers.create(camille, Author.Admin("admin@example.com"))
        appointments.plan(stored.id, Instant.MAX)

        val moved = """{"lastName": "Durand", "phone": "06 12 34 56 78", "address": "Thônes", $appliances}"""
        mockMvc.put("/api/customers/{id}", stored.id) { json(mockMvc, admin, moved) }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("appointment_planned") }
            jsonPath("$") { value(not(hasKey("customer"))) }
        }
        check(customers.find(stored.id) == stored)
    }

    @Test
    fun `refuses the e-mail of another customer, whatever its case, and says why`() {
        customers.create(camille.copy(email = "camille.durand@example.com"), Author.Admin("admin@example.com"))
        val martin =
            customers.create(
                camille.copy(lastName = "Martin", phone = "06 98 76 54 32"),
                Author.Admin("admin@example.com"),
            )

        fun body(email: String) =
            """{"lastName": "Martin", "phone": "06 98 76 54 32", "address": "Annecy", "email": "$email", $appliances}"""
        val used = body("camille.durand@example.com")
        mockMvc.post("/api/customers") { json(mockMvc, admin, used.replace("98 76", "98 77")) }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("email_used") }
            jsonPath("$") { value(not(hasKey("customer"))) }
        }
        mockMvc.put("/api/customers/{id}", martin.id) { json(mockMvc, admin, used) }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("email_used") }
        }
        // Never stored with capitals, so never beside the same address in lower case.
        mockMvc
            .post("/api/customers") { json(mockMvc, admin, body("Camille.Durand@example.com")) }
            .andExpect { status { isBadRequest() } }
        check(customers.list().count { it.fields.email != null } == 1)
    }

    @Test
    fun `deletes a customer`() {
        val stored = customers.create(camille, Author.Admin("admin@example.com"))

        mockMvc
            .delete("/api/customers/{id}", stored.id) {
                with(admin)
                withXsrfToken(mockMvc)
            }.andExpect { status { isNoContent() } }
        check(customers.list().isEmpty())
    }

    @Test
    fun `reads a customer`() {
        val stored = customers.create(camille, Author.Admin("admin@example.com"))

        mockMvc.get("/api/customers/{id}", stored.id) { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.id") { value(stored.id.toString()) }
            jsonPath("$.lastName") { value("Durand") }
        }
    }

    @Test
    fun `tells when there is no such customer`() {
        mockMvc.get("/api/customers/{id}", UUID.randomUUID()) { with(admin) }.andExpect { status { isNotFound() } }
        mockMvc
            .put("/api/customers/{id}", UUID.randomUUID()) {
                json(
                    mockMvc,
                    admin,
                    """{"lastName": "Durand", "phone": "06 12 34 56 78", "address": "Annecy", $appliances}""",
                )
            }.andExpect { status { isNotFound() } }
        mockMvc
            .delete("/api/customers/{id}", UUID.randomUUID()) {
                with(admin)
                withXsrfToken(mockMvc)
            }.andExpect { status { isNotFound() } }
    }

    @Test
    fun `is closed to anybody who is not signed in`() {
        mockMvc.get("/api/customers/{id}", UUID.randomUUID()).andExpect { status { isUnauthorized() } }
        mockMvc
            .post("/api/customers") {
                withXsrfToken(mockMvc)
                contentType = MediaType.APPLICATION_JSON
                content = """{"lastName": "Durand", "phone": "06 12 34 56 78", "address": "Annecy"}"""
            }.andExpect { status { isUnauthorized() } }
        check(customers.list().isEmpty())
    }
}
