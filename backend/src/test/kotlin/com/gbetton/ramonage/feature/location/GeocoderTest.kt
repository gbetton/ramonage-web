package com.gbetton.ramonage.feature.location

import com.gbetton.ramonage.feature.address.AddressServiceException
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

class GeocoderTest {
    private val builder = RestClient.builder().baseUrl("https://geocoding.example/search")
    private val geocoding = MockRestServiceServer.bindTo(builder).build()
    private val geocoder = Geocoder(builder.build())

    private fun answer(score: Double) =
        withSuccess(
            """
            {"type": "FeatureCollection", "features": [
              {"type": "Feature", "geometry": {"type": "Point", "coordinates": [6.128438, 45.901897]},
               "properties": {"label": "12 Rue des Lilas 74000 Annecy", "score": $score, "type": "housenumber"}}
            ]}
            """.trimIndent(),
            MediaType.APPLICATION_JSON,
        )

    @Test
    fun `locates the address found by the geocoding service`() {
        geocoding
            .expect(requestTo(startsWith("https://geocoding.example/search?")))
            .andExpect(queryParam("q", "12%20Rue%20des%20Lilas%2074000%20Annecy"))
            .andExpect(queryParam("limit", "1"))
            .andExpect(queryParam("index", "address"))
            .andRespond(answer(score = 0.97))

        assertEquals(Coordinates(45.901897, 6.128438), geocoder.locate("12 Rue des Lilas 74000 Annecy"))
        geocoding.verify()
    }

    @Test
    fun `finds nothing when the service is not sure enough, or finds no address`() {
        geocoding.expect(requestTo(startsWith("https://geocoding.example/search?"))).andRespond(answer(score = 0.3))
        geocoding
            .expect(requestTo(startsWith("https://geocoding.example/search?")))
            .andRespond(withSuccess("""{"type": "FeatureCollection", "features": []}""", MediaType.APPLICATION_JSON))

        assertNull(geocoder.locate("Lieu-dit inconnu"))
        assertNull(geocoder.locate("Nulle part"))
        geocoding.verify()
    }

    @Test
    fun `finds nothing for an address the service refuses`() {
        geocoding
            .expect(requestTo(startsWith("https://geocoding.example/search?")))
            .andRespond(withStatus(HttpStatus.BAD_REQUEST))

        assertNull(geocoder.locate("?"))
    }

    @Test
    fun `tells when the service asks to slow down`() {
        geocoding
            .expect(requestTo(startsWith("https://geocoding.example/search?")))
            .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS))

        assertThrows<AddressServiceException> { geocoder.locate("12 Rue des Lilas 74000 Annecy") }
    }

    @Test
    fun `tells when the service does not answer`() {
        geocoding
            .expect(requestTo(startsWith("https://geocoding.example/search?")))
            .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE))

        assertThrows<AddressServiceException> { geocoder.locate("12 Rue des Lilas 74000 Annecy") }
    }
}
