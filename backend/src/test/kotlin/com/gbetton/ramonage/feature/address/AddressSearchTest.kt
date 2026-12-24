package com.gbetton.ramonage.feature.address

import org.hamcrest.Matchers.startsWith
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient

class AddressSearchTest {
    private val builder = RestClient.builder().baseUrl("https://geocoding.example/search")
    private val geocoding = MockRestServiceServer.bindTo(builder).build()
    private val search = AddressSearch(builder.build())

    @Test
    fun `suggests the addresses of the geocoding service`() {
        geocoding
            .expect(requestTo(startsWith("https://geocoding.example/search?")))
            .andExpect(method(HttpMethod.GET))
            .andExpect(queryParam("q", "12%20rue%20des%20lilas"))
            .andExpect(queryParam("limit", "5"))
            .andExpect(queryParam("autocomplete", "1"))
            .andExpect(queryParam("index", "address"))
            .andRespond(
                withSuccess(
                    """
                    {"type": "FeatureCollection", "features": [
                      {"type": "Feature", "geometry": {"type": "Point", "coordinates": [6.1, 45.9]},
                       "properties": {"label": "12 Rue des Lilas 74000 Annecy", "name": "12 Rue des Lilas",
                                      "postcode": "74000", "city": "Annecy", "score": 0.9, "type": "housenumber"}},
                      {"type": "Feature", "properties": {"label": "Rue des Lilas 73000 Chambéry"}}
                    ]}
                    """.trimIndent(),
                    MediaType.APPLICATION_JSON,
                ),
            )

        val suggestions = search.suggest(" 12 rue des lilas ")

        assertEquals(
            listOf(
                SuggestedAddress("12 Rue des Lilas 74000 Annecy", "12 Rue des Lilas", "74000", "Annecy"),
                SuggestedAddress("Rue des Lilas 73000 Chambéry", null, null, null),
            ),
            suggestions,
        )
        geocoding.verify()
    }

    @Test
    fun `suggests the towns of the geocoding service, each once, with their department`() {
        geocoding
            .expect(requestTo(startsWith("https://geocoding.example/search?")))
            .andExpect(queryParam("q", "saint-pierre"))
            .andExpect(queryParam("type", "municipality"))
            .andExpect(queryParam("limit", "5"))
            .andRespond(
                withSuccess(
                    """
                    {"features": [
                      {"properties": {"label": "Saint-Pierre", "context": "67, Bas-Rhin, Grand Est"}},
                      {"properties": {"label": "Saint-Pierre", "context": "39, Jura, Bourgogne-Franche-Comté"}},
                      {"properties": {"label": "Saint-Pierre", "context": "39, Jura, Bourgogne-Franche-Comté"}},
                      {"properties": {"label": "Saint-Pierre-d'Entremont"}}
                    ]}
                    """.trimIndent(),
                    MediaType.APPLICATION_JSON,
                ),
            )

        assertEquals(
            listOf("Saint-Pierre (67)", "Saint-Pierre (39)", "Saint-Pierre-d'Entremont"),
            search.suggestTowns(" saint-pierre ").map { it.label },
        )
        geocoding.verify()
    }

    @Test
    fun `asks no town for a text too short`() {
        assertTrue(search.suggestTowns(" an ").isEmpty())
        geocoding.verify()
    }

    @Test
    fun `sends the text as it was typed, even with braces, a plus or an ampersand`() {
        geocoding
            .expect(requestTo(startsWith("https://geocoding.example/search?")))
            .andExpect(queryParam("q", "12%20%7Brue%7D%20A%2BB%20%26%20C"))
            .andExpect(queryParam("limit", "5"))
            .andRespond(withSuccess("""{"features": []}""", MediaType.APPLICATION_JSON))

        assertTrue(search.suggest("12 {rue} A+B & C").isEmpty())
        geocoding.verify()
    }

    @Test
    fun `asks nothing for a text too short`() {
        assertTrue(search.suggest(" 12 ").isEmpty())
        geocoding.verify()
    }

    @Test
    fun `tells when the geocoding service fails`() {
        geocoding
            .expect(
                requestTo(startsWith("https://geocoding.example/search?")),
            ).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE))

        assertThrows<AddressServiceException> { search.suggest("12 rue des lilas") }
    }
}
