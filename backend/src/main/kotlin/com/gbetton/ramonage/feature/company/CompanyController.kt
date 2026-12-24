package com.gbetton.ramonage.feature.company

import com.gbetton.ramonage.api.CompanyApi
import com.gbetton.ramonage.api.model.Company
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
    override fun getCompany(): ResponseEntity<Company> = ResponseEntity.ok(Company(phone = store.find().phone))

    override fun getCompanySettings(): ResponseEntity<ApiCompanySettings> =
        ResponseEntity.ok(ApiCompanySettings(phone = store.find().phone))

    override fun changeCompanySettings(companySettings: ApiCompanySettings): ResponseEntity<ApiCompanySettings> {
        val phone = companySettings.phone?.trim()?.takeIf { it.isNotEmpty() }
        if (phone != null && !FrenchPhone.isValid(phone)) {
            return ResponseEntity.badRequest().build()
        }
        // Every request that reaches this route is signed in, checked by SecurityConfig.
        store.save(CompanySettings(phone), by = checkNotNull(signedInAdmin()?.email))
        return getCompanySettings()
    }
}
