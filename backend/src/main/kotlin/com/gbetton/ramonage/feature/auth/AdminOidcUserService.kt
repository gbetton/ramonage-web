package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.feature.admin.AdminDirectory
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService
import org.springframework.security.oauth2.core.OAuth2AuthenticationException
import org.springframework.security.oauth2.core.OAuth2Error
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import org.springframework.stereotype.Component

/** Loads the Google account that signs in, and lets it in only if it is a verified administrator address. */
@Component
class AdminOidcUserService(
    private val admins: AdminDirectory,
) : OAuth2UserService<OidcUserRequest, OidcUser> {
    private val google = OidcUserService()

    override fun loadUser(userRequest: OidcUserRequest): OidcUser = requireAdmin(google.loadUser(userRequest))

    fun requireAdmin(user: OidcUser): OidcUser {
        val email = user.email
        if (email == null || user.emailVerified != true || !admins.isAdmin(email)) {
            throw NotAnAdminException(email)
        }
        return user
    }
}

/** The Google account signed in, but it is not an administrator of this instance. */
class NotAnAdminException(
    val email: String?,
) : OAuth2AuthenticationException(OAuth2Error(ERROR_CODE), "$email is not an administrator of this instance") {
    companion object {
        const val ERROR_CODE = "not_admin"
    }
}
