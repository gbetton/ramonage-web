package com.gbetton.ramonage.feature.address

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.gbetton.ramonage.common.GeoJsonFeatures
import com.gbetton.ramonage.common.timedRestClient
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body

/** A French postal address suggested for the text typed. */
data class SuggestedAddress(
    val label: String,
    val street: String?,
    val postcode: String?,
    val city: String?,
)

/** Suggests French addresses from the Base Adresse Nationale, through the IGN Géoplateforme geocoding service. */
@Component
class AddressSearch(
    private val geocoding: RestClient,
) {
    /** At most [LIMIT] addresses, best first; none for a text shorter than [MIN_LENGTH] characters. */
    fun suggest(text: String): List<SuggestedAddress> {
        val query = text.trim()
        if (query.length < MIN_LENGTH) {
            return emptyList()
        }
        val response =
            try {
                geocoding
                    .get()
                    .uri {
                        // The text is a variable, encoded as a value: braces or a + in it are not read as a template.
                        it
                            .queryParam("q", "{q}")
                            .queryParam("limit", LIMIT)
                            .queryParam("autocomplete", 1)
                            .queryParam("index", "address")
                            .build(query)
                    }.retrieve()
                    .body<GeoJsonFeatures<Properties>>()
            } catch (error: RestClientException) {
                throw AddressServiceException(error)
            }
        return response?.features.orEmpty().mapNotNull { it.properties }.map {
            SuggestedAddress(label = it.label, street = it.name, postcode = it.postcode, city = it.city)
        }
    }

    // The properties of an address found, reduced to what the suggestions need.
    @JsonIgnoreProperties(ignoreUnknown = true)
    data class Properties(
        val label: String,
        val name: String? = null,
        val postcode: String? = null,
        val city: String? = null,
    )

    companion object {
        const val MIN_LENGTH = 3
        const val LIMIT = 5
    }
}

/** The address service did not answer, or not in time. */
class AddressServiceException(
    cause: Throwable,
) : RuntimeException("The address service did not answer", cause)

@Configuration
class AddressSearchConfig {
    /** The client of the geocoding service, which gives up after the configured timeout. */
    @Bean
    fun geocodingClient(properties: AddressProperties): RestClient =
        timedRestClient(properties.searchUrl, properties.timeout)
}
