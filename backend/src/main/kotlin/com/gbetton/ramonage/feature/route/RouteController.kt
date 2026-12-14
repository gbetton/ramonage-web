package com.gbetton.ramonage.feature.route

import com.gbetton.ramonage.api.RouteApi
import com.gbetton.ramonage.api.model.Location
import com.gbetton.ramonage.api.model.RoutePlace
import com.gbetton.ramonage.api.model.RouteSettings
import com.gbetton.ramonage.feature.address.AddressServiceException
import com.gbetton.ramonage.feature.appointment.toApi
import com.gbetton.ramonage.feature.auth.signedInAdmin
import com.gbetton.ramonage.feature.location.Coordinates
import com.gbetton.ramonage.feature.location.Geocoder
import com.gbetton.ramonage.feature.location.RoadLine
import org.springframework.core.io.ByteArrayResource
import org.springframework.core.io.Resource
import org.springframework.http.CacheControl
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Duration
import java.time.OffsetDateTime
import com.gbetton.ramonage.api.model.DayRoute as ApiDayRoute
import com.gbetton.ramonage.api.model.RoadLine as ApiRoadLine
import com.gbetton.ramonage.api.model.RouteStop as ApiRouteStop

@RestController
@RequestMapping("/api")
class RouteController(
    private val settings: RouteSettingsStore,
    private val geocoder: Geocoder,
    private val dayRoutes: DayRoutes,
    private val mapTiles: MapTiles,
) : RouteApi {
    override fun getRouteSettings(): ResponseEntity<RouteSettings> =
        ResponseEntity.ok(RouteSettings(departureAddress = settings.find(signedInEmail())?.address))

    override fun changeRouteSettings(routeSettings: RouteSettings): ResponseEntity<RouteSettings> {
        val email = signedInEmail()
        val address = routeSettings.departureAddress?.trim()?.takeIf { it.isNotEmpty() }
        settings.save(email, address?.let { Departure(it, geocoder.locate(it)) })
        return getRouteSettings()
    }

    override fun getDayRoute(
        from: OffsetDateTime,
        to: OffsetDateTime,
        road: Boolean,
    ): ResponseEntity<ApiDayRoute> {
        val route = dayRoutes.of(signedInEmail(), from.toInstant(), to.toInstant(), road)
        return ResponseEntity.ok(
            ApiDayRoute(
                departure = route.departure?.let { RoutePlace(address = it.address, location = it.location?.toApi()) },
                stops =
                    route.stops.map {
                        ApiRouteStop(
                            appointment = it.appointment.toApi(),
                            location = it.location?.toApi(),
                        )
                    },
                road = route.road?.toApi(),
            ),
        )
    }

    override fun getMapTile(
        z: Int,
        x: Int,
        y: Int,
    ): ResponseEntity<Resource> =
        ResponseEntity
            .ok()
            .contentType(MediaType.IMAGE_PNG)
            // A tile rarely changes: the browser keeps it a week, for this administrator only.
            .cacheControl(CacheControl.maxAge(Duration.ofDays(TILE_DAYS)).cachePrivate())
            .body(ByteArrayResource(mapTiles.tile(z, x, y)))

    @ExceptionHandler(InvalidDayException::class, InvalidTileException::class)
    fun invalid(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()

    @ExceptionHandler(AddressServiceException::class, MapServiceException::class)
    fun unavailable(): ResponseEntity<Unit> = ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build()
}

private const val TILE_DAYS = 7L

// Every request that reaches this controller is signed in, checked by SecurityConfig. Google addresses are
// case-insensitive: they are kept in lower case.
private fun signedInEmail() = checkNotNull(signedInAdmin()?.email).lowercase()

private fun Coordinates.toApi() = Location(latitude = latitude, longitude = longitude)

private fun RoadLine.toApi() =
    ApiRoadLine(meters = meters, seconds = seconds, line = line.map { listOf(it.longitude, it.latitude) })
