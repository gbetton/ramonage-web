package com.gbetton.ramonage.feature.location

/**
 * The longest road wanted: beyond it, a customer is far. Told from the straight line, without the road: surely in
 * meters, and as an estimate in seconds.
 */
sealed interface RoadLimit {
    /** Whether a customer [kilometers] away as the crow flies is taken as beyond the limit, without its road. */
    fun isBeyond(kilometers: Double): Boolean

    /** Whether the [route], once measured, is longer than the limit. */
    fun isBeyond(route: Route): Boolean

    /** A road of at most [meters]: surely beyond when the straight line is longer, as no road is shorter. */
    data class Meters(
        val meters: Int,
    ) : RoadLimit {
        override fun isBeyond(kilometers: Double) = kilometers * METERS_PER_KILOMETER > meters

        override fun isBeyond(route: Route) = route.meters > meters
    }

    /**
     * A drive of at most [seconds]: beyond when the straight line, driven at [CROW_FLIES_SPEED_KMH], takes longer. An
     * estimate: a customer reached by a fast road may be taken as beyond though its drive is a little shorter.
     */
    data class Seconds(
        val seconds: Int,
    ) : RoadLimit {
        override fun isBeyond(kilometers: Double) = kilometers / CROW_FLIES_SPEED_KMH * SECONDS_PER_HOUR > seconds

        override fun isBeyond(route: Route) = route.seconds > seconds
    }

    private companion object {
        const val METERS_PER_KILOMETER = 1000

        // The average speed of a drive between customers, roads winding included: chosen by the user over a bound
        // such as 130 km/h, which would leave out far fewer roads.
        const val CROW_FLIES_SPEED_KMH = 70.0
        const val SECONDS_PER_HOUR = 3600
    }
}
