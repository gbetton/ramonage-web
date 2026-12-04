package com.gbetton.ramonage.feature.address

import org.springframework.boot.context.properties.ConfigurationProperties
import java.net.URI
import java.time.Duration

/** Where the back end asks for address suggestions. */
@ConfigurationProperties("ramonage.address")
data class AddressProperties(
    /** The search endpoint of the IGN Géoplateforme geocoding service (Base Adresse Nationale). */
    val searchUrl: URI,
    /** How long to wait for it: suggestions that come late are no use while typing. */
    val timeout: Duration = DEFAULT_TIMEOUT,
) {
    private companion object {
        val DEFAULT_TIMEOUT: Duration = Duration.ofSeconds(3)
    }
}
