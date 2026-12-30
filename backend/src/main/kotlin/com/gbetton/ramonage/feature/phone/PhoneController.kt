package com.gbetton.ramonage.feature.phone

import com.gbetton.ramonage.api.PhonesApi
import com.gbetton.ramonage.api.model.Phone
import com.gbetton.ramonage.common.EmailAddress
import com.gbetton.ramonage.feature.auth.signedInAdmin
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** For the administrators, checked by RouteAccess: each one only registers and removes their own phones. */
@RestController
@RequestMapping("/api")
class PhoneController(
    private val phones: PhoneStore,
) : PhonesApi {
    override fun registerPhone(phone: Phone): ResponseEntity<Unit> {
        // Checked here, not by the contract: Spring would log the value that breaks one of its rules.
        if (!INSTALLATION_ID.matches(phone.installationId)) return ResponseEntity.badRequest().build()
        phones.register(phone.installationId, currentEmail())
        return ResponseEntity.noContent().build()
    }

    override fun removePhone(phone: Phone): ResponseEntity<Unit> {
        phones.remove(phone.installationId, currentEmail())
        return ResponseEntity.noContent().build()
    }

    private fun currentEmail(): String = EmailAddress.normalize(checkNotNull(signedInAdmin()?.email))

    private companion object {
        val INSTALLATION_ID = Regex("[A-Za-z0-9_-]{1,100}")
    }
}
