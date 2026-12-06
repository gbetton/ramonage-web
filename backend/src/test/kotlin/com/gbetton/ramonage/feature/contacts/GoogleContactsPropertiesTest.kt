package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.feature.instance.InstanceProperties
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.SpringBootTest

@SpringBootTest(classes = [GoogleContactsPropertiesTest.Config::class])
class GoogleContactsPropertiesTest(
    @Autowired private val contacts: GoogleContactsProperties,
    @Autowired private val instance: InstanceProperties,
) {
    @EnableConfigurationProperties(GoogleContactsProperties::class, InstanceProperties::class)
    class Config

    @Test
    fun `the contacts account is the default administrator's`() {
        assertEquals("admin@example.com", contacts.account)
        assertEquals(instance.defaultAdminEmail, contacts.account)
    }
}
