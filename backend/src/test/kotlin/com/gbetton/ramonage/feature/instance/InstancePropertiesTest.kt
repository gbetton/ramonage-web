package com.gbetton.ramonage.feature.instance

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.SpringBootTest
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
        fun `test instance has its own default administrator`() {
            assertEquals(InstanceId.TEST, instance.id)
            assertEquals("ramonage.jerome.betton.test@gmail.com", instance.defaultAdminEmail)
        }
    }

    @Nested
    @SpringBootTest(classes = [Config::class])
    @ActiveProfiles("production")
    inner class ProductionInstance(
        @Autowired private val instance: InstanceProperties,
    ) {
        @Test
        fun `production instance has its own default administrator`() {
            assertEquals(InstanceId.PRODUCTION, instance.id)
            assertEquals("ramonage.jerome.betton@gmail.com", instance.defaultAdminEmail)
        }
    }
}
