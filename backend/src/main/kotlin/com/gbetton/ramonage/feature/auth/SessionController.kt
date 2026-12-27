package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.api.SessionApi
import com.gbetton.ramonage.api.model.CurrentAdmin
import com.gbetton.ramonage.api.model.Session
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api")
class SessionController(
    private val publicSite: PublicSite,
    private val customerAccounts: CustomerAccounts,
) : SessionApi {
    override fun getSession(): ResponseEntity<Session> =
        ResponseEntity.ok(
            Session(
                signedInAs =
                    when {
                        signedInAdmin() != null -> Session.SignedInAs.ADMINISTRATOR
                        signedInCustomer() != null -> Session.SignedInAs.CUSTOMER
                        else -> Session.SignedInAs.NOBODY
                    },
                publicSiteOpen = publicSite.isOpen(),
                customerAccountOpen = customerAccounts.areOpen(),
            ),
        )

    override fun getCurrentAdmin(): ResponseEntity<CurrentAdmin> {
        val user = signedInAdmin()
        val email = user?.email ?: return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        return ResponseEntity.ok(CurrentAdmin(email = email, name = user.fullName))
    }
}
