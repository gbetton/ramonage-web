package com.gbetton.ramonage.feature.admin

import com.gbetton.ramonage.common.EmailAddress
import com.gbetton.ramonage.feature.instance.InstanceProperties
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

/** An administrator of the instance, as the app shows it. */
data class Administrator(
    /** In lower case. */
    val email: String,
    val name: String?,
    /** Set by the instance's configuration: it can always sign in and cannot be removed. */
    val primary: Boolean,
    /** Null for the primary administrator. */
    val addedAt: Instant?,
)

/** Published once an administrator is removed, in the same transaction, for what was only granted to them. */
data class AdminRemoved(
    /** In lower case. */
    val email: String,
)

/**
 * Tells which Google accounts are administrators of this instance, and manages them: the primary administrator of
 * the instance's configuration, and the administrators added in the app.
 */
@Component
class AdminDirectory(
    private val instance: InstanceProperties,
    private val store: AdminStore,
    private val events: ApplicationEventPublisher,
) {
    private val primaryEmail = normalize(instance.defaultAdminEmail)

    fun isAdmin(email: String): Boolean = normalize(email).let { it == primaryEmail || store.exists(it) }

    /** Whether it is the administrator of the instance's configuration, who alone opens the site to the visitors. */
    fun isPrimary(email: String): Boolean = normalize(email) == primaryEmail

    /** The primary administrator first, then the others in the order they were added. */
    fun list(): List<Administrator> =
        listOf(Administrator(primaryEmail, name = null, primary = true, addedAt = null)) +
            store.findAll().filter { it.email != primaryEmail }.map { it.toAdministrator() }

    /** Adds an administrator, on behalf of the signed-in administrator [addedBy]. */
    fun add(
        email: String,
        name: String?,
        addedBy: String,
    ): Administrator {
        val address = normalize(email)
        val displayName = name?.trim()?.takeIf { it.isNotEmpty() }
        validate(address, displayName)
        // The primary administrator is not stored, but it is already an administrator too.
        val added = if (address == primaryEmail) null else store.insert(address, displayName, normalize(addedBy))
        return added?.toAdministrator() ?: throw AlreadyAdminException(address)
    }

    /** Changes the name shown for an administrator added in the app; a blank name shows none. */
    fun rename(
        email: String,
        name: String?,
    ): Administrator {
        val address = normalize(email)
        val displayName = name?.trim()?.takeIf { it.isNotEmpty() }
        validateName(displayName)
        if (address == primaryEmail) {
            throw ProtectedAdminException("The name of the primary administrator is not stored")
        }
        return store.updateName(address, displayName)?.toAdministrator() ?: throw UnknownAdminException(address)
    }

    /** Removes an administrator, on behalf of the signed-in administrator [removedBy]. */
    @Transactional
    fun remove(
        email: String,
        removedBy: String,
    ) {
        val address = normalize(email)
        if (address == primaryEmail || address == normalize(removedBy)) {
            throw ProtectedAdminException("$address is the primary or the signed-in administrator")
        }
        if (!store.delete(address)) {
            throw UnknownAdminException(address)
        }
        events.publishEvent(AdminRemoved(address))
    }

    private fun validate(
        address: String,
        displayName: String?,
    ) {
        if (!EmailAddress.isValid(address)) {
            throw InvalidAdminException("Not a valid address: $address")
        }
        validateName(displayName)
    }

    private fun validateName(displayName: String?) {
        if (displayName != null && displayName.length > MAX_NAME_LENGTH) {
            throw InvalidAdminException("The name is longer than $MAX_NAME_LENGTH characters")
        }
    }

    private fun StoredAdmin.toAdministrator() = Administrator(email, name, primary = false, addedAt = addedAt)

    private companion object {
        const val MAX_NAME_LENGTH = 120

        fun normalize(email: String) = EmailAddress.normalize(email)
    }
}

class InvalidAdminException(
    message: String,
) : RuntimeException(message)

class AlreadyAdminException(
    email: String,
) : RuntimeException("$email is already an administrator")

class UnknownAdminException(
    email: String,
) : RuntimeException("$email is not an administrator")

class ProtectedAdminException(
    message: String,
) : RuntimeException(message)
