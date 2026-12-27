package com.gbetton.ramonage.feature.opening

import com.gbetton.ramonage.api.OpeningApi
import com.gbetton.ramonage.feature.admin.AdminDirectory
import com.gbetton.ramonage.feature.auth.signedInAdmin
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import com.gbetton.ramonage.api.model.SiteOpening as ApiSiteOpening

@RestController
@RequestMapping("/api")
class SiteOpeningController(
    private val store: SiteOpeningStore,
    private val memory: SiteOpeningMemory,
    private val admins: AdminDirectory,
) : OpeningApi {
    override fun getSiteOpening(): ResponseEntity<ApiSiteOpening> =
        store.find().let {
            ResponseEntity.ok(ApiSiteOpening(publicSite = it.publicSite, customerAccount = it.customerAccount))
        }

    override fun changeSiteOpening(siteOpening: ApiSiteOpening): ResponseEntity<ApiSiteOpening> {
        // Every request that reaches this route is signed in, checked by RouteAccess.
        val email = checkNotNull(signedInAdmin()?.email)
        if (!admins.isPrimary(email)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build()
        }
        store.save(
            SiteOpening(publicSite = siteOpening.publicSite, customerAccount = siteOpening.customerAccount),
            by = email,
        )
        memory.forget()
        return getSiteOpening()
    }
}
