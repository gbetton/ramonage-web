package com.gbetton.ramonage.feature.location

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.gbetton.ramonage.common.timedRestClient
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body
import java.net.URI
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
    constructor(properties: RouteProperties) : this(timedRestClient(properties.url, properties.timeout))

    /** The fastest road from [from] to [to]; throws [RouteServiceException] when the service does not answer. */
    fun between(
        from: Coordinates,
        to: Coordinates,
    ): Route {
        val response = fetch(from, to, RoadChoice.FASTEST, withLine = false)
        val distance = response?.distance
        val duration = response?.duration
        if (distance == null || duration == null) {
            throw RouteServiceException(IllegalStateException("No distance nor duration in the answer"))
        }
        return Route(meters = distance, seconds = duration)
    }

    /**
     * The road from [from] to [to], the fastest or the shortest as [choice] says, with its line simplified; throws
     * [RouteServiceException] when the service does not answer.
     */
    fun line(
        from: Coordinates,
        to: Coordinates,
        choice: RoadChoice,
    ): RoadLine {
        val response = fetch(from, to, choice, withLine = true)
        val distance = response?.distance
        val duration = response?.duration
        val line = response?.geometry?.coordinates?.filter { it.size >= 2 }
        if (distance == null || duration == null || line.isNullOrEmpty()) {
            throw RouteServiceException(IllegalStateException("No distance, duration nor line in the answer"))
        }
        val points = line.map { (longitude, latitude) -> Coordinates(latitude, longitude) }
        return RoadLine(distance, duration, simplified(points, LINE_TOLERANCE_DEGREES))
    }

    // Asks the service for the road, with its line when [withLine]; throws RouteServiceException when it fails.
    private fun fetch(
        from: Coordinates,
        to: Coordinates,
        choice: RoadChoice,
        withLine: Boolean,
    ): RouteResponse? =
        try {
            routing
                .get()
                .uri {
                    it
                        .queryParam("resource", "bdtopo-osrm")
                        .queryParam("profile", "car")
                        .queryParam("optimization", choice.value)
                        .queryParam("start", from.text())
                        .queryParam("end", to.text())
                        .queryParam("distanceUnit", "meter")
                        .queryParam("timeUnit", "second")
                        .apply { if (withLine) queryParam("geometryFormat", "geojson") }
                        .queryParam("getSteps", false)
                        .queryParam("getBbox", false)
                        .build()
                }.retrieve()
                .body<RouteResponse>()
        } catch (error: RestClientException) {
            throw RouteServiceException(error)
        }

    /**
     * "6.128438,45.901897": the longitude, then the latitude, as the service reads a point; in plain decimals, never
     * "4.0E-4" near the Greenwich meridian, which crosses France.
     */
    private fun Coordinates.text() = String.format(Locale.ROOT, "%.6f,%.6f", longitude, latitude)

    // The answer of the routing service, reduced to the length, the time and the line of the road.
    @JsonIgnoreProperties(ignoreUnknown = true)
    data class RouteResponse(
        val distance: Double? = null,
        val duration: Double? = null,
        val geometry: GeoJsonPoints? = null,
    )

    /** A GeoJSON line: its points, each a longitude then a latitude. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    data class GeoJsonPoints(
        val coordinates: List<List<Double>>? = null,
    )

    private companion object {
        // About 5 meters: the line still follows the roads, with far fewer points to send.
        const val LINE_TOLERANCE_DEGREES = 0.00005
    }
}

/** Which road to take between two places: the fastest, or the shortest. */
enum class RoadChoice(
    val value: String,
) {
    FASTEST("fastest"),
    SHORTEST("shortest"),
}

/** A road through several places, in order: its length, its time, and its points. */
data class RoadLine(
    val meters: Double,
    val seconds: Double,
    val line: List<Coordinates>,
)

/** The routing service did not answer, or not in time. */
class RouteServiceException(
    cause: Throwable,
) : RuntimeException("The routing service did not answer", cause)
