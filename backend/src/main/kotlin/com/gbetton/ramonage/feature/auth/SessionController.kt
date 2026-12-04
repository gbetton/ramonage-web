package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.api.SessionApi
import com.gbetton.ramonage.api.model.CurrentAdmin
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api")
class SessionController : SessionApi {
    override fun getCurrentAdmin(): ResponseEntity<CurrentAdmin> {
        // Every signed-in user is an administrator with an e-mail address, checked by AdminOidcUserService.
        val user = SecurityContextHolder.getContext().authentication?.principal as? OidcUser
        val email = user?.email ?: return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        return ResponseEntity.ok(CurrentAdmin(email = email, name = user.fullName))
    }
}
