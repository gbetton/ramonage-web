package com.gbetton.ramonage.feature.sample

import org.springframework.boot.context.properties.ConfigurationProperties
import java.net.URI
import java.time.Duration

/**
 * The sample data of a local test instance: 100 fictitious customers around the departure address, set only in the
 * local settings so that the published code never tells where it is. Blank: no sample data.
 */
@ConfigurationProperties("ramonage.sample-data")
data class SampleDataProperties(
    val departureAddress: String = "",
    /** The reverse endpoint of the IGN Géoplateforme geocoding service: the address nearest to a point. */
    val reverseUrl: URI,
    val timeout: Duration = DEFAULT_TIMEOUT,
) {
    private companion object {
        val DEFAULT_TIMEOUT: Duration = Duration.ofSeconds(5)
    }
}
