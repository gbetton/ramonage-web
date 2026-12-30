package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.appointment.AppointmentDate
import com.gbetton.ramonage.feature.appointment.NextAppointments
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.history.InMemoryChangeLogConfig
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import io.mockk.slot
import org.hamcrest.Matchers.contains
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

// Each test starts from an empty list of customers: the in-memory store is part of the context.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@WebMvcTest(CustomerPageController::class)
@WithAppSecurity
@Import(
    CustomerBook::class,
    CustomerConflicts::class,
    CustomerControllerTest.InMemoryCustomerStoreConfig::class,
    InMemoryChangeLogConfig::class,
)
class CustomerPageControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val customers: CustomerBook,
    @Autowired private val store: CustomerStore,
    @Autowired controller: CustomerPageController,
) {
    @MockkBean
    private lateinit var nextAppointments: NextAppointments

    private val now = Instant.parse("2026-12-07T10:00:00Z")

    // The customers whose next appointments were asked, at the last page asked.
    private val asked = slot<Collection<UUID>>()

    init {
        controller.clock = Clock.fixed(now, ZoneOffset.UTC)
    }

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    private fun add(vararg lastNames: String) =
        lastNames.map { name ->
            customers
                .create(
                    CustomerInput(
                        firstName = "Camille",
                        lastName = name,
                        phone = anotherPhone(),
                        email = null,
                        address = "12 Rue des Lilas 74000 Annecy",
                        notes = null,
                        inserts = setOf(Insert.WOOD),
                        fluePipe = true,
                        heatingSystems = setOf(HeatingSystem.WOOD_STOVE),
                    ),
                    Author.Admin("admin@example.com"),
                ).id
        }

    private fun noNextAppointment() {
        every { nextAppointments.of(capture(asked), now) } returns emptyMap()
    }

    @Test
    fun `gives ten customers a page, the first page by default, with how many there are`() {
        noNextAppointment()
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
        noNextAppointment()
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
    fun `gives the customers who share an e-mail when asked, and always how many they are`() {
        noNextAppointment()
        add("Durand")
        // Stored without the check, as before it was refused.
        listOf("Martin", "Petit").forEach {
            store.insert(camilleFields.copy(lastName = it, phone = anotherPhone()), "admin@example.com")
        }

        mockMvc.get("/api/customers/page") { with(admin) }.andExpect {
            jsonPath("$.total") { value(3) }
            jsonPath("$.sharedEmailCount") { value(2) }
        }
        mockMvc.get("/api/customers/page?sharedEmail=true") { with(admin) }.andExpect {
            jsonPath("$.customers[*].lastName") { value(contains("Martin", "Petit")) }
            jsonPath("$.total") { value(2) }
        }
    }

    @Test
    fun `refuses a page before the first`() {
        mockMvc.get("/api/customers/page?page=0") { with(admin) }.andExpect { status { isBadRequest() } }
    }

    @Test
    fun `gives an empty page past the last one, even the last page there can be`() {
        noNextAppointment()
        add("Durand")

        mockMvc.get("/api/customers/page?page=${Int.MAX_VALUE}") { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.customers.length()") { value(0) }
            jsonPath("$.total") { value(1) }
            jsonPath("$.nextAppointments.length()") { value(0) }
        }
    }

    @Test
    fun `gives the next appointment of the customers of the page alone, from now on`() {
        val ids = add(*Array(12) { "Client%02d".format(it) })
        val appointmentId = UUID.fromString("0f8e2d7a-4b1c-4e9d-8a6f-3c2b1a0d9e8f")
        every { nextAppointments.of(capture(asked), now) } returns
            mapOf(ids[1] to AppointmentDate(appointmentId, Instant.parse("2026-12-10T13:30:00Z")))

        mockMvc.get("/api/customers/page") { with(admin) }.andExpect {
            status { isOk() }
            content {
                json(
                    """
                    {"nextAppointments": [{"customerId": "${ids[1]}",
                      "appointment": {"id": "$appointmentId", "startsAt": "2026-12-10T13:30:00Z"}}]}
                    """,
                    JsonCompareMode.LENIENT,
                )
            }
        }
        assertEquals(ids.take(10).toSet(), asked.captured.toSet())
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
