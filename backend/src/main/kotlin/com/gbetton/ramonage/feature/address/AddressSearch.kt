package com.gbetton.ramonage.feature.address

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body
import java.net.http.HttpClient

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
                    .body<GeocodingResponse>()
            } catch (error: RestClientException) {
                throw AddressServiceException(error)
            }
        return response?.features.orEmpty().map { it.properties }.map {
            SuggestedAddress(label = it.label, street = it.name, postcode = it.postcode, city = it.city)
        }
    }

    // The GeoJSON answer of the geocoding service, reduced to what the suggestions need.
    @JsonIgnoreProperties(ignoreUnknown = true)
    data class GeocodingResponse(
        val features: List<Feature>? = null,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class Feature(
        val properties: Properties,
    )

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
    fun geocodingClient(properties: AddressProperties): RestClient {
        val http = HttpClient.newBuilder().connectTimeout(properties.timeout).build()
        return RestClient
            .builder()
            .baseUrl(properties.searchUrl.toString())
            .requestFactory(JdkClientHttpRequestFactory(http).apply { setReadTimeout(properties.timeout) })
            .build()
    }
}
