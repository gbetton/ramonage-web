package com.gbetton.ramonage.feature.instance

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.SmartInitializingSingleton
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component

/**
 * Keeps the data of the two instances apart: the database remembers the instance it was first started with, and an
 * application configured for the other instance refuses to start on it.
 *
 * It runs once every bean is created, so after the Flyway migrations, but before the web server opens its port: an
 * application on the wrong database never serves a request.
 */
@Component
class InstanceDatabaseGuard(
    private val jdbcClient: JdbcClient,
    private val instance: InstanceProperties,
) : SmartInitializingSingleton {
    override fun afterSingletonsInstantiated() {
        verify()
    }

    fun verify() {
        jdbcClient
            .sql("INSERT INTO instance (id) VALUES (:id) ON CONFLICT (singleton) DO NOTHING")
            .param("id", instance.id.value)
            .update()
        val databaseInstance = jdbcClient.sql("SELECT id FROM instance").query(String::class.java).single()
        check(databaseInstance == instance.id.value) {
            "This database belongs to the $databaseInstance instance, but this application serves the " +
                "${instance.id.value} instance: check SPRING_PROFILES_ACTIVE and SPRING_DATASOURCE_URL."
        }
        logger.info("Serving the {} instance", instance.id.value)
    }

    private companion object {
        val logger = LoggerFactory.getLogger(InstanceDatabaseGuard::class.java)
    }
}
