package com.gbetton.ramonage.feature.location

import org.hamcrest.Matchers.startsWith
import org.junit.jupiter.api.Assertions.assertEquals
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

class RoadRoutesTest {
    private val builder = RestClient.builder().baseUrl("https://routing.example/route")
    private val routing = MockRestServiceServer.bindTo(builder).build()
    private val routes = RoadRoutes(builder.build())
    private val annecy = Coordinates(45.901897, 6.128438)
    private val seynod = Coordinates(45.865, 6.0761)

    @Test
    fun `measures the fastest road by car`() {
        routing
            .expect(requestTo(startsWith("https://routing.example/route?")))
            .andExpect(queryParam("resource", "bdtopo-osrm"))
            .andExpect(queryParam("profile", "car"))
            .andExpect(queryParam("optimization", "fastest"))
            .andExpect(queryParam("start", "6.128438,45.901897"))
            .andExpect(queryParam("end", "6.076100,45.865000"))
            .andExpect(queryParam("distanceUnit", "meter"))
            .andExpect(queryParam("timeUnit", "second"))
            .andRespond(
                withSuccess(
                    """{"profile": "car", "distance": 9362.5, "duration": 1724.9, "portions": []}""",
                    MediaType.APPLICATION_JSON,
                ),
            )

        assertEquals(Route(meters = 9362.5, seconds = 1724.9), routes.between(annecy, seynod))
        routing.verify()
    }

    @Test
    fun `writes a point near the Greenwich meridian in plain decimals`() {
        routing
            .expect(requestTo(startsWith("https://routing.example/route?")))
            .andExpect(queryParam("start", "-0.000400,44.837789"))
            .andRespond(withSuccess("""{"distance": 1200.0, "duration": 180.0}""", MediaType.APPLICATION_JSON))

        routes.between(Coordinates(44.837789, -0.0004), seynod)
        routing.verify()
    }

    @Test
    fun `tells when the service does not answer, or gives no road`() {
        routing
            .expect(requestTo(startsWith("https://routing.example/route?")))
            .andRespond(withStatus(HttpStatus.BAD_GATEWAY))
        routing
            .expect(requestTo(startsWith("https://routing.example/route?")))
            .andRespond(withSuccess("""{"profile": "car"}""", MediaType.APPLICATION_JSON))

        assertThrows<RouteServiceException> { routes.between(annecy, seynod) }
        assertThrows<RouteServiceException> { routes.between(annecy, seynod) }
    }

    @Test
    fun `draws the road chosen between two places, with its line`() {
        routing
            .expect(requestTo(startsWith("https://routing.example/route?")))
            .andExpect(queryParam("optimization", "shortest"))
            .andExpect(queryParam("start", "6.128438,45.901897"))
            .andExpect(queryParam("end", "6.076100,45.865000"))
            .andExpect(queryParam("geometryFormat", "geojson"))
            .andRespond(
                withSuccess(
                    """
                    {"distance": 9000.0, "duration": 900.0, "geometry": {"type": "LineString",
                    "coordinates": [[6.128438, 45.901897], [6.1, 45.88], [6.0761, 45.865]]}}
                    """.trimIndent(),
                    MediaType.APPLICATION_JSON,
                ),
            )

        assertEquals(
            RoadLine(9_000.0, 900.0, listOf(annecy, Coordinates(45.88, 6.1), seynod)),
            routes.line(annecy, seynod, RoadChoice.SHORTEST),
        )
        routing.verify()
    }

    @Test
    fun `tells when the service gives no line`() {
        routing
            .expect(requestTo(startsWith("https://routing.example/route?")))
            .andRespond(withSuccess("""{"distance": 1200.0, "duration": 180.0}""", MediaType.APPLICATION_JSON))

        assertThrows<RouteServiceException> { routes.line(annecy, seynod, RoadChoice.FASTEST) }
    }
}
