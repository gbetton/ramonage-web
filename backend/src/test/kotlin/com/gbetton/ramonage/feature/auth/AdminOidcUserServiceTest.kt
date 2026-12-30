package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.feature.admin.AdminDirectory
import com.gbetton.ramonage.feature.admin.InMemoryAdminStore
import com.gbetton.ramonage.feature.instance.InstanceId
import com.gbetton.ramonage.feature.instance.InstanceProperties
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.security.oauth2.core.oidc.OidcIdToken
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import java.time.Instant

class AdminOidcUserServiceTest {
    private val admins =
        AdminDirectory(InstanceProperties(InstanceId.TEST, "admin@example.com"), InMemoryAdminStore(), mockk())
    private val service = AdminOidcUserService(admins)

    @Test
    fun `lets the administrator in`() {
        val user = googleUser("admin@example.com")

        assertSame(user, service.requireAdmin(user))
    }

    @Test
    fun `lets in an administrator added in the app`() {
        admins.add("secretariat@example.com", name = null, addedBy = "admin@example.com")
        val user = googleUser("secretariat@example.com")

        assertSame(user, service.requireAdmin(user))
    }

    @Test
    fun `ignores the case of the address`() {
        val user = googleUser("Admin@Example.com")

        assertSame(user, service.requireAdmin(user))
    }

    @Test
    fun `refuses an account that is not an administrator`() {
        val error = assertThrows<NotAnAdminException> { service.requireAdmin(googleUser("guest@example.com")) }

        assertEquals("guest@example.com", error.email)
        assertEquals(NotAnAdminException.ERROR_CODE, error.error.errorCode)
    }

    @Test
    fun `refuses an address that Google has not verified`() {
        assertThrows<NotAnAdminException> { service.requireAdmin(googleUser("admin@example.com", verified = false)) }
    }

    @Test
    fun `refuses an account without an address`() {
        val error = assertThrows<NotAnAdminException> { service.requireAdmin(googleUser(email = null)) }

        assertNull(error.email)
    }

    private fun googleUser(
        email: String?,
        verified: Boolean = true,
    ): OidcUser {
        val claims = mutableMapOf<String, Any>("sub" to "123", "email_verified" to verified)
        email?.let { claims["email"] = it }
        val now = Instant.now()
        return DefaultOidcUser(emptyList(), OidcIdToken("token", now, now.plusSeconds(60), claims))
    }
}
