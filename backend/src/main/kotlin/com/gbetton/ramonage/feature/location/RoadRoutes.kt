package com.gbetton.ramonage.feature.location

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body
import java.net.URI
import java.net.http.HttpClient
import java.time.Duration
import java.util.Locale

/** Where the back end asks for the road between two places. */
@ConfigurationProperties("ramonage.routes")
data class RouteProperties(
    /** The route endpoint of the IGN Géoplateforme routing service. */
    val url: URI,
    /** How long to wait for it, for each route. */
    val timeout: Duration = DEFAULT_TIMEOUT,
) {
    private companion object {
        val DEFAULT_TIMEOUT: Duration = Duration.ofSeconds(5)
    }
}

/** The road from one place to another, by car. */
data class Route(
    val meters: Double,
    val seconds: Double,
)

/** Measures the road by car between two places, with the IGN Géoplateforme routing service. */
@Component
class RoadRoutes internal constructor(
    private val routing: RestClient,
) {
    @Autowired
    constructor(properties: RouteProperties) : this(client(properties))

    /** The fastest road from [from] to [to]; throws [RouteServiceException] when the service does not answer. */
    fun between(
        from: Coordinates,
        to: Coordinates,
    ): Route {
        val response =
            try {
                routing
                    .get()
                    .uri {
                        it
                            .queryParam("resource", "bdtopo-osrm")
                            .queryParam("profile", "car")
                            .queryParam("optimization", "fastest")
                            .queryParam("start", from.text())
                            .queryParam("end", to.text())
                            .queryParam("distanceUnit", "meter")
                            .queryParam("timeUnit", "second")
                            .queryParam("getSteps", false)
                            .queryParam("getBbox", false)
                            .build()
                    }.retrieve()
                    .body<RouteResponse>()
            } catch (error: RestClientException) {
                throw RouteServiceException(error)
            }
        val distance = response?.distance
        val duration = response?.duration
        if (distance == null || duration == null) {
            throw RouteServiceException(IllegalStateException("No distance nor duration in the answer"))
        }
        return Route(meters = distance, seconds = duration)
    }

    /**
     * "6.128438,45.901897": the longitude, then the latitude, as the service reads a point; in plain decimals, never
     * "4.0E-4" near the Greenwich meridian, which crosses France.
     */
    private fun Coordinates.text() = String.format(Locale.ROOT, "%.6f,%.6f", longitude, latitude)

    // The answer of the routing service, reduced to the length and the time of the road.
    @JsonIgnoreProperties(ignoreUnknown = true)
    data class RouteResponse(
        val distance: Double? = null,
        val duration: Double? = null,
    )

    private companion object {
        /** The client of the routing service, which gives up after the configured timeout. */
        fun client(properties: RouteProperties): RestClient {
            val http = HttpClient.newBuilder().connectTimeout(properties.timeout).build()
            return RestClient
                .builder()
                .baseUrl(properties.url.toString())
                .requestFactory(JdkClientHttpRequestFactory(http).apply { setReadTimeout(properties.timeout) })
                .build()
        }
    }
}

/** The routing service did not answer, or not in time. */
class RouteServiceException(
    cause: Throwable,
) : RuntimeException("The routing service did not answer", cause)
