package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.address.AddressServiceException
import com.gbetton.ramonage.feature.location.Coordinates
import org.hamcrest.Matchers.startsWith
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient

class ReverseGeocoderTest {
    private val builder = RestClient.builder().baseUrl("https://geocoding.example/reverse")
    private val service = MockRestServiceServer.bindTo(builder).build()
    private val reverse = ReverseGeocoder(builder.build())
    private val point = Coordinates(45.95, 6.2)

    @Test
    fun `finds the house nearest to the point`() {
        service
            .expect(requestTo(startsWith("https://geocoding.example/reverse?")))
            .andExpect(queryParam("lon", "6.2"))
            .andExpect(queryParam("lat", "45.95"))
            .andExpect(queryParam("type", "housenumber"))
            .andRespond(
                withSuccess(
                    """
                    {"type": "FeatureCollection", "features": [
                      {"type": "Feature", "geometry": {"type": "Point", "coordinates": [6.21, 45.96]},
                       "properties": {"label": "4 Chemin de l'Exemple 74000 Ville", "type": "housenumber"}}
                    ]}
                    """.trimIndent(),
                    MediaType.APPLICATION_JSON,
                ),
            )

        assertEquals("4 Chemin de l'Exemple 74000 Ville" to Coordinates(45.96, 6.21), reverse.addressNear(point))
        service.verify()
    }

    @Test
    fun `finds nothing where there is no house`() {
        service
            .expect(requestTo(startsWith("https://geocoding.example/reverse?")))
            .andRespond(withSuccess("""{"type": "FeatureCollection", "features": []}""", MediaType.APPLICATION_JSON))

        assertNull(reverse.addressNear(point))
    }

    @Test
    fun `tells when the service does not answer`() {
        service
            .expect(requestTo(startsWith("https://geocoding.example/reverse?")))
            .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE))

        assertThrows<AddressServiceException> { reverse.addressNear(point) }
    }
}
