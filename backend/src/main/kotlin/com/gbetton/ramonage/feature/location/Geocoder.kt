package com.gbetton.ramonage.feature.location

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.gbetton.ramonage.feature.address.AddressServiceException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body

/** Locates French addresses, with the IGN Géoplateforme geocoding service that also suggests them. */
@Component
class Geocoder(
    private val geocoding: RestClient,
) {
    /**
     * Where the address is, or null when the service finds none close enough to it, or refuses it; throws
     * [AddressServiceException] when the service does not answer, or asks to slow down.
     */
    fun locate(address: String): Coordinates? {
        val response =
            try {
                geocoding
                    .get()
                    .uri {
                        // A variable, encoded as a value: braces or a + in the address are not read as a template.
                        it
                            .queryParam("q", "{q}")
                            .queryParam("limit", 1)
                            .queryParam("index", "address")
                            .build(address)
                    }.retrieve()
                    .body<GeocodingResponse>()
            } catch (error: HttpClientErrorException) {
                // An address the service cannot read is not found; too many requests is the service unavailable.
                if (error.statusCode == HttpStatus.TOO_MANY_REQUESTS) throw AddressServiceException(error)
                return null
            } catch (error: RestClientException) {
                throw AddressServiceException(error)
            }
        val best =
            response
                ?.features
                .orEmpty()
                .firstOrNull()
                ?.takeIf { (it.properties.score ?: 0.0) >= MIN_SCORE }
        return best?.geometry?.coordinates?.let { (longitude, latitude) -> Coordinates(latitude, longitude) }
    }

    // The GeoJSON answer of the geocoding service, reduced to what the location needs.
    @JsonIgnoreProperties(ignoreUnknown = true)
    data class GeocodingResponse(
        val features: List<Feature>? = null,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class Feature(
        val geometry: Geometry? = null,
        val properties: Properties = Properties(),
    )

    /** A point: its longitude, then its latitude. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    data class Geometry(
        val coordinates: List<Double>,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class Properties(
        val score: Double? = null,
    )

    private companion object {
        // How sure the service must be that it found the address, from 0 to 1: below, it is likely another place.
        const val MIN_SCORE = 0.5
    }
}
