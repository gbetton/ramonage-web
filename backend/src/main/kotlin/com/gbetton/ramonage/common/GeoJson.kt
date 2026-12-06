package com.gbetton.ramonage.common

import com.fasterxml.jackson.annotation.JsonIgnoreProperties

/** A GeoJSON answer of the IGN Géoplateforme, reduced to its features and the [P] properties a caller needs. */
@JsonIgnoreProperties(ignoreUnknown = true)
data class GeoJsonFeatures<P>(
    val features: List<GeoJsonFeature<P>>? = null,
) {
    /** The first feature, if any. */
    fun first(): GeoJsonFeature<P>? = features.orEmpty().firstOrNull()
}

@JsonIgnoreProperties(ignoreUnknown = true)
data class GeoJsonFeature<P>(
    val geometry: GeoJsonPoint? = null,
    val properties: P? = null,
)

/** A point: its longitude, then its latitude. */
@JsonIgnoreProperties(ignoreUnknown = true)
data class GeoJsonPoint(
    val coordinates: List<Double>,
)
