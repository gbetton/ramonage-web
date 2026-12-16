package com.gbetton.ramonage.feature.appointment

import com.gbetton.ramonage.feature.location.Coordinates
import com.gbetton.ramonage.feature.location.Route
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

/** The way from an appointment's customer to the next customer of the day, and its road when it was measured. */
data class AppointmentLeg(
    val appointmentId: UUID,
    val customerId: UUID,
    val nextCustomerId: UUID,
    /** The road kept with the appointment, if any: maybe between places that have changed since. */
    val measured: MeasuredRoad?,
)

/** A road, and the places it was measured between. */
data class MeasuredRoad(
    val from: Coordinates,
    val to: Coordinates,
    val route: Route,
)

/** Where the road from each appointment to the next one of its day is kept, with the appointment. */
interface AppointmentLegs {
    /** Each appointment that starts in the period, but the last of its day in the period, in the order of start. */
    fun between(
        from: Instant,
        to: Instant,
    ): List<AppointmentLeg>

    /** Keeps the road from the appointment to the next one; nothing if the appointment was deleted meanwhile. */
    fun save(
        appointmentId: UUID,
        road: MeasuredRoad,
    )
}

@Repository
class JdbcAppointmentLegs(
    private val jdbcClient: JdbcClient,
) : AppointmentLegs {
    override fun between(
        from: Instant,
        to: Instant,
    ): List<AppointmentLeg> =
        jdbcClient
            .sql(
                """
                SELECT * FROM (
                    SELECT appointment.*, lead(customer_id) OVER (
                        PARTITION BY (starts_at AT TIME ZONE :zone)::date ORDER BY starts_at, id
                    ) AS next_customer_id
                    FROM appointment WHERE starts_at >= :from AND starts_at < :to
                ) AS day WHERE next_customer_id IS NOT NULL ORDER BY starts_at, id
                """.trimIndent(),
            ).param("zone", FRANCE.id)
            .param("from", OffsetDateTime.ofInstant(from, ZoneOffset.UTC))
            .param("to", OffsetDateTime.ofInstant(to, ZoneOffset.UTC))
            .query { rs, _ ->
                AppointmentLeg(
                    appointmentId = rs.getObject("id", UUID::class.java),
                    customerId = rs.getObject("customer_id", UUID::class.java),
                    nextCustomerId = rs.getObject("next_customer_id", UUID::class.java),
                    measured = rs.measuredRoad(),
                )
            }.list()

    override fun save(
        appointmentId: UUID,
        road: MeasuredRoad,
    ) {
        jdbcClient
            .sql(
                """
                UPDATE appointment SET
                    travel_from_latitude = :fromLatitude, travel_from_longitude = :fromLongitude,
                    travel_to_latitude = :toLatitude, travel_to_longitude = :toLongitude,
                    travel_meters = :meters, travel_seconds = :seconds
                WHERE id = :id
                """.trimIndent(),
            ).param("fromLatitude", road.from.latitude)
            .param("fromLongitude", road.from.longitude)
            .param("toLatitude", road.to.latitude)
            .param("toLongitude", road.to.longitude)
            .param("meters", road.route.meters)
            .param("seconds", road.route.seconds)
            .param("id", appointmentId)
            .update()
    }

    private fun ResultSet.measuredRoad(): MeasuredRoad? {
        getDouble("travel_meters")
        if (wasNull()) {
            return null
        }
        return MeasuredRoad(
            from = Coordinates(getDouble("travel_from_latitude"), getDouble("travel_from_longitude")),
            to = Coordinates(getDouble("travel_to_latitude"), getDouble("travel_to_longitude")),
            route = Route(meters = getDouble("travel_meters"), seconds = getDouble("travel_seconds")),
        )
    }
}
