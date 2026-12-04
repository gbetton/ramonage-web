package com.gbetton.ramonage.feature.auth

import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.core.oidc.user.OidcUser

/**
 * The Google account of the administrator who sent the current request, or null if nobody is signed in. Every
 * signed-in user is an administrator with an address, checked by [AdminOidcUserService].
 */
fun signedInAdmin(): OidcUser? = SecurityContextHolder.getContext().authentication?.principal as? OidcUser
