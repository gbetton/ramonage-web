package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.feature.instance.InstanceProperties
import org.springframework.stereotype.Component

/**
 * Tells which Google accounts are administrators of this instance. For now only the default administrator of the
 * instance's configuration; the administrators managed in the app come with their own feature.
 */
@Component
class AdminDirectory(
    private val instance: InstanceProperties,
) {
    // Google addresses are case-insensitive.
    fun isAdmin(email: String): Boolean = email.equals(instance.defaultAdminEmail, ignoreCase = true)
}
