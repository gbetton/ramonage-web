package com.gbetton.ramonage.feature.history

import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.util.UUID

// What the migrations make of the history that an instance already holds.
// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
class HistoryCustomerMigrationTest {
    private val dataSource = DriverManagerDataSource(postgres.jdbcUrl, postgres.username, postgres.password)
    private val jdbcClient = JdbcClient.create(dataSource)

    private val camille = UUID.randomUUID()
    private val paul = UUID.randomUUID()
    private val deletedCustomer = UUID.randomUUID()
    private val visit = UUID.randomUUID()
    private val givenToPaul = UUID.randomUUID()
    private val deletedVisit = UUID.randomUUID()

    private fun flyway(target: String) =
        Flyway
            .configure()
            .dataSource(dataSource)
            .cleanDisabled(false)
            .target(target)
            .load()

    @BeforeEach
    fun fillTheHistoryAsBefore() {
        flyway("57").run {
            clean()
            migrate()
        }
        customer(camille, "Camille", "06 12 34 56 78")
        customer(paul, "Paul", "06 12 34 56 79")
        appointment(visit, camille, day = 10)
        appointment(givenToPaul, paul, day = 11)
        change("customer", camille, "Camille Durand")
        change("customer", deletedCustomer, "Marc Durand", action = "delete")
        change("appointment", visit, "Camille Durand")
        change("appointment", givenToPaul, "Camille Durand")
        change("appointment", givenToPaul, "Paul Durand", action = "update", fields = "{customer}")
        change("appointment", deletedVisit, "Camille Durand", action = "delete")
    }

    private fun customer(
        id: UUID,
        firstName: String,
        phone: String,
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO customer (id, first_name, last_name, phone, address, inserts, flue_pipe, heating_systems,
                    created_by, updated_by)
                VALUES (:id, :firstName, 'Durand', :phone, 'Annecy', '{}', false, '{}', 'a@b.fr', 'a@b.fr')
                """,
            ).param("id", id)
            .param("firstName", firstName)
            .param("phone", phone)
            .update()
    }

    private fun appointment(
        id: UUID,
        customerId: UUID,
        day: Int,
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO appointment (id, customer_id, starts_at, duration_minutes, created_by, updated_by)
                VALUES (:id, :customerId, make_timestamptz(2027, 1, :day, 9, 0, 0), 60, 'a@b.fr', 'a@b.fr')
                """,
            ).param("id", id)
            .param("customerId", customerId)
            .param("day", day)
            .update()
    }

    /** Adds a change, and the appointment sent to Google Calendar for it. */
    private fun change(
        subject: String,
        recordId: UUID,
        name: String,
        action: String = "create",
        fields: String = "{}",
    ) {
        val id =
            jdbcClient
                .sql(
                    """
                    INSERT INTO change_log (subject, record_id, customer_name, action, changed_fields, done_by)
                    VALUES (:subject, :recordId, :name, :action, CAST(:fields AS TEXT[]), 'a@b.fr') RETURNING id
                    """,
                ).param("subject", subject)
                .param("recordId", recordId)
                .param("name", name)
                .param("action", action)
                .param("fields", fields)
                .query(Long::class.java)
                .single()
        if (subject == "appointment") {
            jdbcClient
                .sql("INSERT INTO calendar_sync (appointment_id, change_id, done_by) VALUES (:id, :change, 'a@b.fr')")
                .param("id", recordId)
                .param("change", id)
                .update()
        }
    }

    /** A failure to send the appointment without a change, which names the customer itself. */
    private fun failureWithoutChange(
        appointmentId: UUID,
        name: String,
        age: String = "0 days",
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO calendar_sync
                    (appointment_id, failure, customer_name, starts_at, duration_minutes, done_by, done_at)
                VALUES (:id, 'google-refused', :name, now(), 60, 'a@b.fr', now() - CAST(:age AS INTERVAL))
                """,
            ).param("id", appointmentId)
            .param("name", name)
            .param("age", age)
            .update()
    }

    private fun customersOf(table: String): List<UUID?> =
        jdbcClient
            .sql("SELECT customer_id FROM $table ORDER BY id")
            .query { rs, _ -> rs.getObject("customer_id", UUID::class.java) }
            .list()

    @Test
    fun `links each line to its customer, but for those of a deleted appointment or of the customer it had before`() {
        failureWithoutChange(visit, "Camille Durand")
        failureWithoutChange(givenToPaul, "Camille Durand", age = "1 day")
        failureWithoutChange(deletedVisit, "Camille Durand")

        flyway("58").migrate()

        assertEquals(listOf(camille, deletedCustomer, camille, null, paul, null), customersOf("change_log"))
        assertEquals(listOf(camille, null, paul, null, camille, null, null), customersOf("calendar_sync"))
    }

    private fun namesIn(table: String): List<String?> =
        jdbcClient
            .sql("SELECT customer_name FROM $table ORDER BY id")
            .query { rs, _ -> rs.getString(1) }
            .list()

    @Test
    fun `forgets the names of the customers deleted, and those of the lines linked to nobody`() {
        failureWithoutChange(visit, "Camille Durand")
        failureWithoutChange(deletedVisit, "Camille Durand")
        listOf(camille to "Camille Durand", deletedCustomer to "Marc Durand").forEach { (id, name) ->
            jdbcClient
                .sql(
                    """
                    INSERT INTO contact_sync (customer_id, customer_name, action, done_by)
                    VALUES (:id, :name, 'create', 'a@b.fr')
                    """,
                ).param("id", id)
                .param("name", name)
                .update()
        }

        flyway("59").migrate()

        assertEquals(listOf("Camille Durand", "", "Camille Durand", "", "Paul Durand", ""), namesIn("change_log"))
        assertEquals(listOf("Camille Durand", ""), namesIn("contact_sync"))
        assertEquals(listOf("Camille Durand", ""), namesIn("calendar_sync").filterNotNull())
    }

    @Test
    fun `keeps only the identifier of a deleted customer that waits for Google, and what waits for the others`() {
        fun queued(
            id: UUID,
            change: String,
        ) = jdbcClient
            .sql("INSERT INTO contact_sync_queue (kind, change) VALUES ('change', CAST(:change AS JSONB))")
            .param(
                "change",
                """{"customer": {"id": "$id"}, "change": "$change", "by": "admin@example.com", "changeId": 42}""",
            ).update()
        queued(camille, "UPDATED")
        queued(deletedCustomer, "UPDATED")
        queued(deletedCustomer, "DELETED")
        jdbcClient.sql("INSERT INTO contact_sync_queue (kind, done_by) VALUES ('catch-up', 'a@b.fr')").update()

        flyway("59").migrate()

        assertEquals(
            listOf(
                listOf("change", null, null, null, true),
                listOf("deletion", deletedCustomer, "admin@example.com", 42L, false),
                listOf("catch-up", null, "a@b.fr", null, false),
            ),
            jdbcClient
                .sql("SELECT * FROM contact_sync_queue ORDER BY id")
                .query { rs, _ ->
                    listOf("kind", "customer_id", "done_by", "change_id").map { rs.getObject(it) } +
                        (rs.getString("change") != null)
                }.list(),
        )
    }

    private companion object {
        @Container
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
