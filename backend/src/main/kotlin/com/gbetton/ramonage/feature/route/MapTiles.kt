package com.gbetton.ramonage.feature.route

import com.gbetton.ramonage.common.timedRestClient
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body
import java.net.URI
import java.time.Duration

/** Where the back end asks for the tiles of the map. */
@ConfigurationProperties("ramonage.map-tiles")
data class MapTileProperties(
    /** The WMTS endpoint of the IGN Géoplateforme. */
    val url: URI,
    /** How long to wait for it, for each tile. */
    val timeout: Duration = DEFAULT_TIMEOUT,
) {
    private companion object {
        val DEFAULT_TIMEOUT: Duration = Duration.ofSeconds(5)
    }
}

/** The tiles of the Plan IGN v2, in Web Mercator, from the IGN Géoplateforme. */
@Component
class MapTiles internal constructor(
    private val wmts: RestClient,
) {
    @Autowired
    constructor(properties: MapTileProperties) : this(timedRestClient(properties.url, properties.timeout))

    /**
     * The PNG of the tile at zoom [z], column [x] and row [y]; throws [InvalidTileException] for a tile off the map,
     * and [MapServiceException] when the service does not answer.
     */
    fun tile(
        z: Int,
        x: Int,
        y: Int,
    ): ByteArray {
        requireOnMap(z, x, y)
        return try {
            wmts
                .get()
                .uri {
                    it
                        .queryParam("SERVICE", "WMTS")
                        .queryParam("REQUEST", "GetTile")
                        .queryParam("VERSION", "1.0.0")
                        .queryParam("LAYER", "GEOGRAPHICALGRIDSYSTEMS.PLANIGNV2")
                        .queryParam("STYLE", "normal")
                        .queryParam("FORMAT", "image/png")
                        .queryParam("TILEMATRIXSET", "PM")
                        .queryParam("TILEMATRIX", z)
                        .queryParam("TILEROW", y)
                        .queryParam("TILECOL", x)
                        .build()
                }.retrieve()
                .body<ByteArray>()
        } catch (error: RestClientException) {
            throw MapServiceException(error)
        } ?: throw MapServiceException(IllegalStateException("No tile in the answer"))
    }

    private fun requireOnMap(
        z: Int,
        x: Int,
        y: Int,
    ) {
        if (z !in 0..MAX_ZOOM || x !in 0 until (1 shl z) || y !in 0 until (1 shl z)) {
            throw InvalidTileException()
        }
    }

    private companion object {
        // The most detailed level of the Plan IGN v2.
        const val MAX_ZOOM = 19
    }
}

/** The tile is not on the map. */
class InvalidTileException : RuntimeException("The tile is not on the map")

/** The map service did not answer, or not in time. */
class MapServiceException(
    cause: Throwable,
) : RuntimeException("The map service did not answer", cause)
