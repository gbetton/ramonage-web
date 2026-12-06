package com.gbetton.ramonage.feature.instance

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration
import org.springframework.test.context.ActiveProfiles

class InstancePropertiesTest {
    @EnableConfigurationProperties(InstanceProperties::class)
    class Config

    @Nested
    @SpringBootTest(classes = [Config::class])
    @ActiveProfiles("test")
    inner class TestInstance(
        @Autowired private val instance: InstanceProperties,
    ) {
        @Test
        fun `test instance takes its default administrator from the settings`() {
            assertEquals(InstanceId.TEST, instance.id)
            assertEquals("admin@example.com", instance.defaultAdminEmail)
        }
    }

    @Nested
    @SpringBootTest(classes = [Config::class])
    @ActiveProfiles("production")
    inner class ProductionInstance(
        @Autowired private val instance: InstanceProperties,
    ) {
        @Test
        fun `production instance takes its default administrator from the settings`() {
            assertEquals(InstanceId.PRODUCTION, instance.id)
            assertEquals("admin@example.com", instance.defaultAdminEmail)
        }
    }

    @Nested
    inner class Validation {
        private val runner =
            ApplicationContextRunner()
                .withConfiguration(
                    AutoConfigurations.of(
                        ConfigurationPropertiesAutoConfiguration::class.java,
                        ValidationAutoConfiguration::class.java,
                    ),
                ).withUserConfiguration(Config::class.java)
                .withPropertyValues("ramonage.instance.id=test")

        @Test
        fun `starts with a default administrator`() {
            runner
                .withPropertyValues("ramonage.instance.default-admin-email=admin@example.com")
                .run { context -> assertEquals(null, context.startupFailure) }
        }

        @Test
        fun `refuses to start without a default administrator`() {
            runner.run { context -> assertTrue(context.startupFailure != null) }
        }

        @Test
        fun `refuses to start with a default administrator that is not an e-mail address`() {
            runner
                .withPropertyValues("ramonage.instance.default-admin-email=not-an-address")
                .run { context -> assertTrue(context.startupFailure != null) }
        }
    }
}
