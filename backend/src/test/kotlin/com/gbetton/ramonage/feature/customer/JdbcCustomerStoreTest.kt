package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.history.ChangeLog
import com.gbetton.ramonage.feature.history.ChangedField
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.dao.DuplicateKeyException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcCustomerStoreTest(
    @Autowired private val store: JdbcCustomerStore,
    @Autowired private val customers: CustomerBook,
    @Autowired private val changes: ChangeLog,
    @Autowired private val transactions: TransactionTemplate,
    @Autowired private val jdbcClient: JdbcClient,
) {
    private fun customer(
        firstName: String?,
        lastName: String,
    ) = camilleFields.copy(
        firstName = firstName,
        lastName = lastName,
        phone = anotherPhone(),
        email = null,
        notes = null,
    )

    private val input =
        CustomerInput(
            firstName = null,
            lastName = "Durand",
            phone = "06 12 34 56 78",
            email = "camille.durand@example.com",
            address = "Annecy",
            notes = null,
            inserts = emptySet(),
            fluePipe = false,
            heatingSystems = emptySet(),
        )

    @BeforeEach
    fun emptyTheTable() {
        jdbcClient.sql("DELETE FROM customer").update()
    }

    @Test
    @Transactional // Keeps SET LOCAL and EXPLAIN on the same connection, and rolls the setting back.
    fun `reads the list in the order of an index, without sorting`() {
        // The table is too small for the planner to prefer an index: forbid the full scan to see whether one fits.
        jdbcClient.sql("SET LOCAL enable_seqscan = off").update()
        val plan =
            jdbcClient
                .sql("EXPLAIN ${JdbcCustomerStore.FIND_ALL}")
                .query(String::class.java)
                .list()
                .joinToString("\n")

        assertTrue(plan.contains("Index Scan using customer_list_order"), plan)
        assertFalse(plan.contains("Sort"), plan)
    }

    @Test
    fun `keeps every field`() {
        val fields = camilleFields.copy(phone = "+33 6 12 34 56 78")

        val stored = store.insert(fields, by = "admin@example.com")

        assertEquals(fields, stored.fields)
        assertEquals(listOf(stored), store.findAll())
    }

    @Test
    fun `keeps every appliance, and changes them`() {
        val all =
            customer("Camille", "Durand").copy(
                inserts = Insert.entries.toSet(),
                fluePipe = false,
                heatingSystems = HeatingSystem.entries.toSet(),
            )
        val stored = store.insert(all, by = "admin@example.com")
        assertEquals(all, stored.fields)

        val updated =
            store.update(
                stored.id,
                all.copy(inserts = setOf(Insert.OIL), fluePipe = true, heatingSystems = setOf(HeatingSystem.CESA)),
                by = "admin@example.com",
            )

        assertEquals(setOf(Insert.OIL), updated?.fields?.inserts)
        assertEquals(true, updated?.fields?.fluePipe)
        assertEquals(setOf(HeatingSystem.CESA), updated?.fields?.heatingSystems)
    }

    @Test
    fun `reads a customer added before the appliances were recorded`() {
        jdbcClient
            .sql(
                """
                INSERT INTO customer (id, last_name, phone, address, created_by, updated_by)
                VALUES (:id, 'Durand', '06 12 34 56 78', 'Annecy', 'admin@example.com', 'admin@example.com')
                """.trimIndent(),
            ).param("id", UUID.randomUUID())
            .update()

        val fields = store.findAll().single().fields
        assertEquals(emptySet<Insert>(), fields.inserts)
        assertEquals(false, fields.fluePipe)
        assertEquals(emptySet<HeatingSystem>(), fields.heatingSystems)
    }

    @Test
    fun `refuses an unknown appliance`() {
        assertThrows<DataIntegrityViolationException> {
            jdbcClient
                .sql(
                    """
                    INSERT INTO customer (id, last_name, phone, address, inserts, created_by, updated_by)
                    VALUES (:id, 'Durand', '06 12 34 56 78', 'Annecy', '{coal}', 'admin@example.com', 'admin@example.com')
                    """.trimIndent(),
                ).param("id", UUID.randomUUID())
                .update()
        }
    }

    @Test
    fun `sorts the customers by name, ignoring the case`() {
        store.insert(customer("Paul", "lefèvre"), by = "admin@example.com")
        store.insert(customer("Élise", "Martin"), by = "admin@example.com")
        store.insert(customer("Camille", "Durand"), by = "admin@example.com")
        store.insert(customer("Alex", "Durand"), by = "admin@example.com")

        assertEquals(
            listOf("Alex Durand", "Camille Durand", "Paul lefèvre", "Élise Martin"),
            store.findAll().map { "${it.fields.firstName} ${it.fields.lastName}" },
        )
    }

    @Test
    fun `changes the details of a customer and remembers when`() {
        val stored = store.insert(customer("Camille", "Durand"), by = "admin@example.com")

        val updated = store.update(stored.id, customer(null, "Durand-Martin"), by = "secretariat@example.com")

        assertEquals("Durand-Martin", updated?.fields?.lastName)
        assertNull(updated?.fields?.firstName)
        assertEquals(stored.createdAt, updated?.createdAt)
        assertTrue(updated!!.updatedAt >= stored.updatedAt)
        assertEquals(
            "secretariat@example.com",
            jdbcClient.sql("SELECT updated_by FROM customer").query(String::class.java).single(),
        )
        assertNull(store.update(UUID.randomUUID(), customer("Camille", "Durand"), by = "admin@example.com"))
    }

    @Test
    fun `gives the customers who share an e-mail, together, with how many there are`() {
        assertEquals(0, store.findPage(null, sharedEmail = false, offset = 0, limit = 10).sharedEmailCount)
        listOf("Martin" to "b@example.com", "Durand" to "a@example.com", "Petit" to "b@example.com")
            .plus(listOf("Zola" to "a@example.com", "Roux" to "alone@example.com", "Blanc" to null, "Noir" to null))
            .forEach { (name, email) ->
                store.insert(customer("Camille", name).copy(email = email), by = "admin@example.com")
            }

        val page = store.findPage(null, sharedEmail = true, offset = 0, limit = 10)

        assertEquals(listOf("Durand", "Zola", "Martin", "Petit"), page.customers.map { it.fields.lastName })
        assertEquals(4, page.total)
        assertEquals(4, page.sharedEmailCount)
        assertEquals(4, store.findPage("roux", sharedEmail = false, offset = 0, limit = 10).sharedEmailCount)
        assertEquals(1, store.findPage("zola", sharedEmail = true, offset = 0, limit = 10).total)
        assertEquals(0, store.findPage("roux", sharedEmail = true, offset = 0, limit = 10).total)
    }

    @Test
    fun `finds the customers with an e-mail, several when they share it`() {
        val camille = store.insert(camilleFields, by = "admin@example.com")
        val alice =
            store.insert(
                camilleFields.copy(lastName = "Arnaud", phone = anotherPhone()),
                by = "admin@example.com",
            )
        store.insert(customer("Paul", "Lefèvre"), by = "admin@example.com")

        assertEquals(listOf(alice, camille), store.findByEmail("camille.durand@example.com"))
        assertEquals(emptyList<StoredCustomer>(), store.findByEmail("paul@example.com"))
    }

    @Test
    fun `gives an e-mail to a single customer, even when several are saved at once`() {
        val refusals = refusalsAtOnce { input.copy(phone = anotherPhone()) }

        refusals.forEach { assertInstanceOf(CustomerEmailUsedException::class.java, it) }
        assertEquals(1, store.findAll().size)
    }

    @Test
    fun `gives a phone to a single customer, even when several are saved at once in its two forms`() {
        val refusals =
            refusalsAtOnce { writer ->
                val phone = if (writer % 2 == 0) "06 12 34 56 78" else "+33 6 12 34 56 78"
                input.copy(phone = phone, email = "customer$writer@example.com")
            }

        val holder = store.findAll().single()
        refusals.forEach {
            assertEquals(holder.id, assertInstanceOf(CustomerPhoneUsedException::class.java, it).holder.id)
        }
    }

    /** Saves [WRITERS] customers at once, with the details of each, and gives why all of them but one were refused. */
    private fun refusalsAtOnce(details: (Int) -> CustomerInput): List<Throwable> {
        val start = CountDownLatch(1)
        val outcomes =
            Executors.newFixedThreadPool(WRITERS).use { writers ->
                val saved =
                    List(WRITERS) { writer ->
                        writers.submit<Result<StoredCustomer>> {
                            start.await()
                            runCatching { customers.create(details(writer), by = Author.Admin("admin@example.com")) }
                        }
                    }
                start.countDown()
                saved.map { it.get() }
            }
        return outcomes.mapNotNull { it.exceptionOrNull() }.also { assertEquals(WRITERS - 1, it.size) }
    }

    @Test
    fun `finds the customer with a phone, in either form, and lets nobody store it twice`() {
        val camille = store.insert(camilleFields, by = "admin@example.com")
        val paul = store.insert(customer("Paul", "Lefèvre").copy(phone = "+33 6 98 76 54 32"), by = "a@b.fr")

        assertEquals(camille, store.findByPhone("06 12 34 56 78"))
        assertEquals(camille, store.findByPhone("+33 6 12 34 56 78"))
        assertEquals(paul, store.findByPhone("06 98 76 54 32"))
        assertNull(store.findByPhone("04 50 11 22 33"))
        // By the database itself, whoever writes.
        assertThrows<DuplicateKeyException> {
            store.insert(customer("Hugo", "Arnaud").copy(phone = "+33 6 12 34 56 78"), by = "a@b.fr")
        }
    }

    @Test
    @Transactional // The lock holds until the end of a transaction, and needs one.
    fun `saves a customer while another e-mail and another phone are locked`() {
        store.lockUnique(input.phone, "camille.durand@example.com")

        val saved =
            CompletableFuture
                .supplyAsync {
                    customers.create(
                        input.copy(phone = "06 98 76 54 32", email = "paul@example.com"),
                        by = Author.Admin("admin@example.com"),
                    )
                }.get(10, TimeUnit.SECONDS)

        assertEquals("paul@example.com", saved.fields.email)
    }

    @Test
    fun `keeps both changes of a customer whose contact details and installation are saved at once`() {
        val camille = store.insert(customer("Camille", "Durand"), by = "admin@example.com").id
        Executors.newFixedThreadPool(2).use { writers ->
            repeat(ROUNDS) { round ->
                val address = "$round Rue des Lilas 74000 Annecy"
                val fluePipe = round % 2 == 0
                val start = CountDownLatch(1)
                val saved =
                    listOf<() -> Unit>(
                        { customers.updateContactDetails(camille, "04 50 11 22 33", address, Author.Customer) },
                        { customers.updateInstallation(camille, emptySet(), fluePipe, emptySet(), Author.Customer) },
                    ).map { save ->
                        writers.submit {
                            start.await()
                            save()
                        }
                    }
                start.countDown()
                saved.forEach { it.get(10, TimeUnit.SECONDS) }

                val stored = customers.find(camille).fields
                assertEquals(address to fluePipe, stored.address to stored.fluePipe)
            }
        }
    }

    @Test
    fun `tells what an administrator changed since the change that a customer was saving`() {
        val camille = store.insert(customer("Camille", "Durand").copy(phone = input.phone), by = "admin@example.com").id
        val admin = Author.Admin("admin@example.com")

        val saved =
            transactions.execute {
                customers.updateContactDetails(camille, "04 50 11 22 33", "Annecy", Author.Customer)
                CompletableFuture
                    .supplyAsync { customers.update(camille, input, admin) }
                    .also { awaitWaitingWriter() }
            }

        assertEquals(input.phone, saved.get(10, TimeUnit.SECONDS).fields.phone)
        val latest = changes.latest(limit = 1).single().change
        assertEquals(admin.recorded, latest.by)
        assertTrue(ChangedField.PHONE in latest.changedFields, "${latest.changedFields}")
    }

    /** Waits until another transaction waits for this one. */
    private fun awaitWaitingWriter() {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (!jdbcClient
                .sql("SELECT EXISTS (SELECT 1 FROM pg_locks WHERE NOT granted)")
                .query(Boolean::class.java)
                .single()
        ) {
            check(System.nanoTime() < deadline) { "No other transaction waits" }
            Thread.sleep(10)
        }
    }

    @Test
    fun `deletes a customer`() {
        val stored = store.insert(customer("Camille", "Durand"), by = "admin@example.com")

        assertEquals(stored, store.delete(stored.id))
        assertNull(store.delete(stored.id))
        assertTrue(store.findAll().isEmpty())
    }

    @Test
    fun `gives a page of the customers in the order of the list, with how many there are`() {
        val names = listOf("Martin", "Durand", "Petit", "Bernard", "Roux")
        names.forEach { store.insert(customer("Camille", it), by = "admin@example.com") }

        val page = store.findPage(null, sharedEmail = false, offset = 2, limit = 2)

        assertEquals(listOf("Martin", "Petit"), page.customers.map { it.fields.lastName })
        assertEquals(5, page.total)
        assertEquals(
            emptyList<StoredCustomer>(),
            store.findPage(null, sharedEmail = false, offset = 10, limit = 2).customers,
        )
        assertEquals(
            emptyList<StoredCustomer>(),
            store.findPage(null, sharedEmail = false, offset = Long.MAX_VALUE, limit = 2).customers,
        )
    }

    @Test
    fun `searches the name either way, the phone, the e-mail and the address, ignoring case, accents and spaces`() {
        val elise =
            store.insert(
                camilleFields.copy(
                    firstName = "Élise",
                    lastName = "Martin",
                    phone = "06 98 76 54 32",
                    email = "elise@example.com",
                    address = "8 Place de l'Église 74150 Rumilly",
                ),
                by = "admin@example.com",
            )
        store.insert(customer("Paul", "Lefèvre"), by = "admin@example.com")

        listOf("elise martin", "MARTIN Élise", "0698", "ELISE@", "eglise", "rumilly").forEach { search ->
            val page = store.findPage(search, sharedEmail = false, offset = 0, limit = 10)
            assertEquals(listOf(elise.id), page.customers.map { it.id }, search)
            assertEquals(1, page.total, search)
        }
        assertEquals(2, store.findPage("e", sharedEmail = false, offset = 0, limit = 10).total)
        assertEquals(0, store.findPage("Durand", sharedEmail = false, offset = 0, limit = 10).total)
    }

    companion object {
        private const val WRITERS = 8
        private const val ROUNDS = 20

        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
