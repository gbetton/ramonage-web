package com.gbetton.ramonage.feature.route

import com.gbetton.ramonage.feature.location.Coordinates
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

/** Where the day routes of an administrator start and end, and where it is: null when it was not found. */
data class Departure(
    val address: String,
    val location: Coordinates?,
)

/** Where the route settings of each administrator are kept. */
interface RouteSettingsStore {
    /** The departure of the administrator with this address, in lower case, or null when there is none. */
    fun find(email: String): Departure?

    /** Keeps the [departure] of the administrator, or forgets it when null. */
    fun save(
        email: String,
        departure: Departure?,
    )
}

@Repository
class JdbcRouteSettingsStore(
    private val jdbcClient: JdbcClient,
) : RouteSettingsStore {
    override fun find(email: String): Departure? =
        jdbcClient
            .sql("SELECT departure_address, latitude, longitude FROM admin_route_settings WHERE email = :email")
            .param("email", email)
            .query { rs, _ ->
                // A null column reads as 0: wasNull tells it apart, right after each read.
                val latitude = rs.getDouble("latitude").takeUnless { rs.wasNull() }
                val longitude = rs.getDouble("longitude").takeUnless { rs.wasNull() }
                Departure(
                    address = rs.getString("departure_address"),
                    location = if (latitude == null || longitude == null) null else Coordinates(latitude, longitude),
                )
            }.optional()
            .orElse(null)

    override fun save(
        email: String,
        departure: Departure?,
    ) {
        if (departure == null) {
            jdbcClient.sql("DELETE FROM admin_route_settings WHERE email = :email").param("email", email).update()
            return
        }
        jdbcClient
            .sql(
                """
                INSERT INTO admin_route_settings (email, departure_address, latitude, longitude)
                VALUES (:email, :address, :latitude, :longitude)
                ON CONFLICT (email) DO UPDATE SET departure_address = EXCLUDED.departure_address,
                    latitude = EXCLUDED.latitude, longitude = EXCLUDED.longitude, updated_at = now()
                """.trimIndent(),
            ).param("email", email)
            .param("address", departure.address)
            .param("latitude", departure.location?.latitude)
            .param("longitude", departure.location?.longitude)
            .update()
    }
}
