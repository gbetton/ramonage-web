package com.gbetton.ramonage.feature.auth

import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.core.oidc.user.OidcUser

/**
 * The Google account of the administrator who sent the current request, or null if nobody or a customer is
 * signed in. A Google account in the session is always an administrator's, with an address, checked by
 * [AdminOidcUserService]: a customer, even one who signs in with Google, is kept there as a [SignedInCustomer].
 */
fun signedInAdmin(): OidcUser? = SecurityContextHolder.getContext().authentication?.principal as? OidcUser
