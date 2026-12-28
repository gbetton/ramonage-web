package com.gbetton.ramonage.feature.company

import com.gbetton.ramonage.api.CompanyApi
import com.gbetton.ramonage.api.model.Company
import com.gbetton.ramonage.common.EmailAddress
import com.gbetton.ramonage.common.FrenchPhone
import com.gbetton.ramonage.feature.auth.signedInAdmin
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import com.gbetton.ramonage.api.model.CompanySettings as ApiCompanySettings

@RestController
@RequestMapping("/api")
class CompanyController(
    private val store: CompanySettingsStore,
) : CompanyApi {
    /** For the visitors: only what the public pages show. */
    override fun getCompany(): ResponseEntity<Company> =
        ResponseEntity.ok(
            store.find().let {
                Company(phone = it.phone, email = it.email)
            },
        )

    override fun getCompanySettings(): ResponseEntity<ApiCompanySettings> =
        ResponseEntity.ok(store.find().let { ApiCompanySettings(phone = it.phone, email = it.email) })

    override fun changeCompanySettings(companySettings: ApiCompanySettings): ResponseEntity<ApiCompanySettings> {
        val phone = companySettings.phone?.trim()?.takeIf { it.isNotEmpty() }
        val email = companySettings.email?.let(EmailAddress::normalize)?.takeIf { it.isNotEmpty() }
        val valid = phone?.let(FrenchPhone::isValid) != false && email?.let(EmailAddress::isValid) != false
        if (!valid) {
            return ResponseEntity.badRequest().build()
        }
        // Every request that reaches this route is signed in, checked by RouteAccess.
        store.save(CompanySettings(phone, email), by = checkNotNull(signedInAdmin()?.email))
        return getCompanySettings()
    }
}
