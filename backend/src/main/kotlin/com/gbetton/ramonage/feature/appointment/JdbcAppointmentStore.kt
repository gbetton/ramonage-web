package com.gbetton.ramonage.feature.appointment

import com.gbetton.ramonage.feature.services.getServices
import com.gbetton.ramonage.feature.services.stored
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@Repository
class JdbcAppointmentStore(
    private val jdbcClient: JdbcClient,
) : AppointmentStore {
    override fun findBetween(
        from: Instant,
        to: Instant,
    ): List<StoredAppointment> =
        jdbcClient
            .sql("$SELECT WHERE a.starts_at >= :from AND a.starts_at < :to ORDER BY a.starts_at, a.id")
            .param("from", from.atUtc())
            .param("to", to.atUtc())
            .query { rs, _ -> rs.toStoredAppointment() }
            .list()

    override fun findByCustomer(customerId: UUID): List<StoredAppointment> =
        jdbcClient
            .sql("$SELECT WHERE a.customer_id = :customerId ORDER BY a.starts_at DESC, a.id")
            .param("customerId", customerId)
            .query { rs, _ -> rs.toStoredAppointment() }
            .list()

    override fun customerExists(customerId: UUID): Boolean =
        jdbcClient
            .sql("SELECT EXISTS (SELECT 1 FROM customer WHERE id = :id)")
            .param("id", customerId)
            .query(Boolean::class.java)
            .single()

    override fun datesOf(
        customerId: UUID,
        at: Instant,
    ): AppointmentDates {
        val first = { condition: String ->
            jdbcClient
                .sql("SELECT id, starts_at FROM appointment WHERE customer_id = :customerId AND $condition LIMIT 1")
                .param("customerId", customerId)
                .param("at", at.atUtc())
                .query { rs, _ ->
                    AppointmentDate(
                        rs.getObject("id", UUID::class.java),
                        rs.getObject("starts_at", OffsetDateTime::class.java).toInstant(),
                    )
                }.optional()
                .orElse(null)
        }
        return AppointmentDates(
            next = first("starts_at >= :at ORDER BY starts_at"),
            last = first("starts_at < :at ORDER BY starts_at DESC"),
            planned = first("starts_at + duration_minutes * INTERVAL '1 minute' > :at ORDER BY starts_at"),
        )
    }

    override fun lockForChanges() {
        // Reading stays possible; another writer waits for this transaction to end.
        jdbcClient.sql("LOCK TABLE appointment IN SHARE ROW EXCLUSIVE MODE").update()
    }

    override fun find(id: UUID): StoredAppointment? = jdbcClient.findAppointment(id)

    override fun overlaps(
        from: Instant,
        to: Instant,
        except: UUID?,
    ): Boolean =
        jdbcClient
            .sql(
                """
                SELECT EXISTS (
                    SELECT 1 FROM appointment
                    WHERE starts_at < :to AND starts_at + duration_minutes * INTERVAL '1 minute' > :from
                        AND id IS DISTINCT FROM :except
                )
                """.trimIndent(),
            ).param("from", from.atUtc())
            .param("to", to.atUtc())
            .param("except", except)
            .query(Boolean::class.java)
            .single()

    override fun insert(
        fields: AppointmentFields,
        by: String,
    ): StoredAppointment {
        val id = UUID.randomUUID()
        jdbcClient
            .sql(
                """
                INSERT INTO appointment (
                    id, customer_id, starts_at, duration_minutes, notes, services, created_by, updated_by
                )
                VALUES (:id, :customerId, :startsAt, :durationMinutes, :notes, :services, :by, :by)
                """.trimIndent(),
            ).param("id", id)
            .fields(fields)
            .param("by", by)
            .update()
        return checkNotNull(jdbcClient.findAppointment(id))
    }

    override fun update(
        id: UUID,
        fields: AppointmentFields,
        by: String,
    ): StoredAppointment? {
        val updated =
            jdbcClient
                .sql(
                    """
                    UPDATE appointment SET customer_id = :customerId, starts_at = :startsAt,
                        duration_minutes = :durationMinutes, notes = :notes, services = :services,
                        updated_by = :by, updated_at = now()
                    WHERE id = :id
                    """.trimIndent(),
                ).param("id", id)
                .fields(fields)
                .param("by", by)
                .update()
        return if (updated == 0) null else jdbcClient.findAppointment(id)
    }

    override fun delete(id: UUID): StoredAppointment? =
        jdbcClient
            .sql(
                """
                DELETE FROM appointment a USING customer c WHERE a.id = :id AND c.id = a.customer_id
                RETURNING a.id, a.customer_id, a.starts_at, a.duration_minutes, a.notes, a.services, c.first_name,
                    c.last_name, c.phone, c.address, c.email IS NOT NULL AS has_email
                """.trimIndent(),
            ).param("id", id)
            .query { rs, _ -> rs.toStoredAppointment() }
            .optional()
            .orElse(null)
}

private const val SELECT =
    "SELECT a.id, a.customer_id, a.starts_at, a.duration_minutes, a.notes, a.services, " +
        "c.first_name, c.last_name, c.phone, c.address, c.email IS NOT NULL AS has_email " +
        "FROM appointment a JOIN customer c ON c.id = a.customer_id"

private fun JdbcClient.findAppointment(id: UUID): StoredAppointment? =
    sql("$SELECT WHERE a.id = :id")
        .param("id", id)
        .query { rs, _ -> rs.toStoredAppointment() }
        .optional()
        .orElse(null)

private fun Instant.atUtc() = OffsetDateTime.ofInstant(this, ZoneOffset.UTC)

private fun ResultSet.toStoredAppointment(): StoredAppointment {
    val customerId = getObject("customer_id", UUID::class.java)
    return StoredAppointment(
        id = getObject("id", UUID::class.java),
        fields =
            AppointmentFields(
                customerId = customerId,
                startsAt = getObject("starts_at", OffsetDateTime::class.java).toInstant(),
                durationMinutes = getInt("duration_minutes"),
                notes = getString("notes"),
                services = getServices("services"),
            ),
        customer =
            AppointmentCustomer(
                id = customerId,
                firstName = getString("first_name"),
                lastName = getString("last_name"),
                phone = getString("phone"),
                address = getString("address"),
                hasEmail = getBoolean("has_email"),
            ),
    )
}

private fun JdbcClient.StatementSpec.fields(fields: AppointmentFields) =
    param("customerId", fields.customerId)
        .param("startsAt", fields.startsAt.atUtc())
        .param("durationMinutes", fields.durationMinutes)
        .param("notes", fields.notes)
        .param("services", fields.services.stored())
