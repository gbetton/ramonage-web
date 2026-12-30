package com.gbetton.ramonage.feature.admin

import com.gbetton.ramonage.feature.instance.InstanceId
import com.gbetton.ramonage.feature.instance.InstanceProperties
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class AdminDirectoryTest {
    private val store = InMemoryAdminStore()
    private val events = mutableListOf<Any>()
    private val admins =
        AdminDirectory(InstanceProperties(InstanceId.TEST, "Principal@Example.com"), store) { events += it }

    @Test
    fun `knows the primary administrator, in any case`() {
        assertTrue(admins.isAdmin("principal@example.com"))
        assertTrue(admins.isAdmin("PRINCIPAL@EXAMPLE.COM"))
        assertFalse(admins.isAdmin("guest@example.com"))
    }

    @Test
    fun `lists the primary administrator first, then the others in the order they were added`() {
        admins.add("secretariat@example.com", "Secrétariat", addedBy = "principal@example.com")
        admins.add("alex@example.com", null, addedBy = "principal@example.com")

        val list = admins.list()

        assertEquals(
            listOf("principal@example.com", "secretariat@example.com", "alex@example.com"),
            list.map { it.email },
        )
        assertEquals(listOf(true, false, false), list.map { it.primary })
        assertNull(list.first().addedAt)
        assertEquals("Secrétariat", list[1].name)
    }

    @Test
    fun `adds an administrator in lower case, who can then sign in`() {
        val added = admins.add("  Secretariat@Example.COM ", "  Secrétariat ", addedBy = "Principal@example.com")

        assertEquals("secretariat@example.com", added.email)
        assertEquals("Secrétariat", added.name)
        assertFalse(added.primary)
        assertTrue(admins.isAdmin("secretariat@example.com"))
        assertEquals("principal@example.com", store.findAll().single().addedBy)
    }

    @Test
    fun `keeps no name when it is blank`() {
        assertNull(admins.add("secretariat@example.com", "   ", addedBy = "principal@example.com").name)
    }

    @ParameterizedTest
    @ValueSource(
        strings = ["", "secretariat", "secretariat@example", "secré@example.com", "a b@example.com", "a@b@example.com"],
    )
    fun `refuses an address that is not valid`(email: String) {
        assertThrows<InvalidAdminException> { admins.add(email, null, addedBy = "principal@example.com") }
    }

    @Test
    fun `refuses an address or a name that is too long`() {
        assertThrows<InvalidAdminException> {
            admins.add("${"a".repeat(250)}@example.com", null, addedBy = "principal@example.com")
        }
        assertThrows<InvalidAdminException> {
            admins.add("secretariat@example.com", "a".repeat(121), addedBy = "principal@example.com")
        }
    }

    @Test
    fun `refuses an account that is already an administrator`() {
        admins.add("secretariat@example.com", null, addedBy = "principal@example.com")

        assertThrows<AlreadyAdminException> {
            admins.add("SECRETARIAT@example.com", null, addedBy = "principal@example.com")
        }
        assertThrows<AlreadyAdminException> {
            admins.add(
                "principal@example.com",
                null,
                addedBy = "secretariat@example.com",
            )
        }
    }

    @Test
    fun `renames an administrator added in the app`() {
        admins.add("secretariat@example.com", "Secrétariat", addedBy = "principal@example.com")

        assertEquals("Accueil", admins.rename("Secretariat@example.com", "  Accueil ").name)
        assertEquals("Accueil", admins.list()[1].name)
        assertNull(admins.rename("secretariat@example.com", "  ").name)
        assertNull(admins.list()[1].name)
    }

    @Test
    fun `does not rename the primary administrator, an unknown account, or with a name too long`() {
        admins.add("secretariat@example.com", null, addedBy = "principal@example.com")

        assertThrows<ProtectedAdminException> { admins.rename("principal@example.com", "Principal") }
        assertThrows<UnknownAdminException> { admins.rename("guest@example.com", "Invité") }
        assertThrows<InvalidAdminException> { admins.rename("secretariat@example.com", "a".repeat(121)) }
    }

    @Test
    fun `removes an administrator, who can no longer sign in`() {
        admins.add("secretariat@example.com", null, addedBy = "principal@example.com")

        admins.remove("Secretariat@Example.com", removedBy = "principal@example.com")

        assertFalse(admins.isAdmin("secretariat@example.com"))
        assertEquals(listOf<Any>(AdminRemoved("secretariat@example.com")), events)
    }

    @Test
    fun `never removes the primary administrator`() {
        assertThrows<ProtectedAdminException> {
            admins.remove("PRINCIPAL@example.com", removedBy = "secretariat@example.com")
        }
    }

    @Test
    fun `never removes the signed-in administrator`() {
        admins.add("secretariat@example.com", null, addedBy = "principal@example.com")

        assertThrows<ProtectedAdminException> {
            admins.remove("secretariat@example.com", removedBy = "Secretariat@example.com")
        }
        assertTrue(admins.isAdmin("secretariat@example.com"))
    }

    @Test
    fun `tells when the account is not an administrator`() {
        assertThrows<UnknownAdminException> { admins.remove("guest@example.com", removedBy = "principal@example.com") }
        assertEquals(emptyList<Any>(), events)
    }
}
