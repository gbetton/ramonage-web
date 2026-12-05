package com.gbetton.ramonage.feature.location

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
class JdbcCustomerLocationStore(
    private val jdbcClient: JdbcClient,
) : CustomerLocationStore {
    override fun findToLocate(limit: Int): List<AddressToLocate> =
        jdbcClient
            .sql(
                """
                SELECT customer.id, customer.address
                FROM customer LEFT JOIN customer_location ON customer_location.customer_id = customer.id
                WHERE customer_location.address IS DISTINCT FROM customer.address
                ORDER BY customer.id
                LIMIT :limit
                """.trimIndent(),
            ).param("limit", limit)
            .query { rs, _ -> AddressToLocate(rs.getObject("id", UUID::class.java), rs.getString("address")) }
            .list()

    override fun save(
        customerId: UUID,
        address: String,
        coordinates: Coordinates?,
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO customer_location (customer_id, address, latitude, longitude)
                SELECT id, :address, :latitude, :longitude FROM customer WHERE id = :customerId
                ON CONFLICT (customer_id) DO UPDATE
                SET address = excluded.address, latitude = excluded.latitude, longitude = excluded.longitude,
                    located_at = now()
                """.trimIndent(),
            ).param("customerId", customerId)
            .param("address", address)
            .param("latitude", coordinates?.latitude)
            .param("longitude", coordinates?.longitude)
            .update()
    }

    override fun locationsOf(customerIds: Collection<UUID>): Map<UUID, Coordinates> {
        if (customerIds.isEmpty()) {
            return emptyMap()
        }
        return jdbcClient
            .sql(
                """
                SELECT customer_location.customer_id, customer_location.latitude, customer_location.longitude
                FROM customer_location JOIN customer ON customer.id = customer_location.customer_id
                WHERE customer_location.customer_id IN (:ids)
                  AND customer_location.address = customer.address
                  AND customer_location.latitude IS NOT NULL
                """.trimIndent(),
            ).param("ids", customerIds)
            .query { rs, _ ->
                rs.getObject("customer_id", UUID::class.java) to
                    Coordinates(rs.getDouble("latitude"), rs.getDouble("longitude"))
            }.list()
            .toMap()
    }
}
