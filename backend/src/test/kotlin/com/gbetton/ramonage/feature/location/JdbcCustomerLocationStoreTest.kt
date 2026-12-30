package com.gbetton.ramonage.feature.location

import com.gbetton.ramonage.feature.customer.JdbcCustomerStore
import com.gbetton.ramonage.feature.customer.anotherPhone
import com.gbetton.ramonage.feature.customer.camilleFields
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.simple.JdbcClient
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.util.UUID

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcCustomerLocationStoreTest(
    @Autowired private val store: JdbcCustomerLocationStore,
    @Autowired private val customers: JdbcCustomerStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    private val annecy = Coordinates(45.901897, 6.128438)
    private val seynod = Coordinates(45.8650, 6.0761)

    @BeforeEach
    fun noCustomers() {
        jdbcClient.sql("DELETE FROM customer").update()
    }

    private fun customer(address: String) =
        customers.insert(camilleFields.copy(address = address, phone = anotherPhone()), by = "admin@example.com").id

    @Test
    fun `finds the addresses not located yet, and those changed since`() {
        val camille = customer("12 Rue des Lilas 74000 Annecy")
        val paul = customer("3 Chemin du Lac 74600 Seynod")
        store.save(camille, "12 Rue des Lilas 74000 Annecy", annecy)
        store.save(paul, "Ancienne adresse", seynod)

        assertEquals(listOf(AddressToLocate(paul, "3 Chemin du Lac 74600 Seynod")), store.findToLocate(10))
        assertEquals(1, store.findToLocate(1).size)
    }

    @Test
    fun `gives the locations of the current addresses found, and keeps those not found as located`() {
        val camille = customer("12 Rue des Lilas 74000 Annecy")
        val paul = customer("3 Chemin du Lac 74600 Seynod")
        val nowhere = customer("Lieu-dit inconnu")
        val moved = customer("5 Avenue du Rhône 74000 Annecy")
        store.save(camille, "Ancienne adresse", seynod)
        store.save(camille, "12 Rue des Lilas 74000 Annecy", annecy)
        store.save(paul, "3 Chemin du Lac 74600 Seynod", seynod)
        store.save(nowhere, "Lieu-dit inconnu", null)
        store.save(moved, "Ancienne adresse", seynod)

        assertEquals(
            mapOf(camille to annecy, paul to seynod),
            store.locationsOf(listOf(camille, paul, nowhere, moved, UUID.randomUUID())),
        )
        assertEquals(emptyMap<UUID, Coordinates>(), store.locationsOf(emptyList()))
        assertEquals(listOf(moved), store.findToLocate(10).map { it.customerId })
    }

    @Test
    fun `keeps nothing for a customer deleted meanwhile, and forgets the location with the customer`() {
        val camille = customer("12 Rue des Lilas 74000 Annecy")
        store.save(camille, "12 Rue des Lilas 74000 Annecy", annecy)
        customers.delete(camille)
        store.save(camille, "12 Rue des Lilas 74000 Annecy", annecy)

        assertEquals(0, jdbcClient.sql("SELECT count(*) FROM customer_location").query(Int::class.java).single())
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
