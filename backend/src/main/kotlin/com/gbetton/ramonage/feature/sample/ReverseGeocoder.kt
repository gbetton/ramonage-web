package com.gbetton.ramonage.feature.sample

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.gbetton.ramonage.common.GeoJsonFeatures
import com.gbetton.ramonage.common.timedRestClient
import com.gbetton.ramonage.feature.address.AddressServiceException
import com.gbetton.ramonage.feature.location.Coordinates
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body

/** Finds the French address nearest to a point, with a house number, from the Base Adresse Nationale. */
@Component
class ReverseGeocoder internal constructor(
    private val reverse: RestClient,
) {
    @Autowired
    constructor(properties: SampleDataProperties) : this(timedRestClient(properties.reverseUrl, properties.timeout))

    /**
     * The address nearest to [point], with its label and where it is, or null when there is none; throws
     * [AddressServiceException] when the service does not answer.
     */
    fun addressNear(point: Coordinates): Pair<String, Coordinates>? {
        val response =
            try {
                reverse
                    .get()
                    .uri {
                        it
                            .queryParam("lon", point.longitude)
                            .queryParam("lat", point.latitude)
                            .queryParam("index", "address")
                            .queryParam("type", "housenumber")
                            .queryParam("limit", 1)
                            .build()
                    }.retrieve()
                    .body<GeoJsonFeatures<Properties>>()
            } catch (error: RestClientException) {
                throw AddressServiceException(error)
            }
        val feature = response?.first() ?: return null
        val label = feature.properties?.label
        val coordinates = feature.geometry?.coordinates
        return if (label == null || coordinates == null || coordinates.size < 2) {
            null
        } else {
            label to Coordinates(latitude = coordinates[1], longitude = coordinates[0])
        }
    }

    // The properties of the address found, reduced to what the sample data needs.
    @JsonIgnoreProperties(ignoreUnknown = true)
    data class Properties(
        val label: String? = null,
    )
}
