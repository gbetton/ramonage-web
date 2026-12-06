package com.gbetton.ramonage.feature.location

import kotlin.math.cos
import kotlin.math.hypot

/**
 * The [points] of a line without those within [tolerance] degrees of the line drawn without them (Douglas-Peucker):
 * the first and the last are always kept. The longitudes are narrowed as on the map, at the latitude of the first
 * point.
 */
fun simplified(
    points: List<Coordinates>,
    tolerance: Double,
): List<Coordinates> {
    if (points.size <= 2) return points
    val narrowing = cos(Math.toRadians(points.first().latitude))
    val kept =
        BooleanArray(points.size).also {
            it[0] = true
            it[points.lastIndex] = true
        }
    // The spans still to look at, rather than a recursion: a road can have tens of thousands of points.
    val spans = ArrayDeque(listOf(0 to points.lastIndex))
    while (spans.isNotEmpty()) {
        val (first, last) = spans.removeLast()
        var farthest = -1
        var distance = tolerance
        for (index in first + 1 until last) {
            val away = distanceToSegment(points[index], points[first], points[last], narrowing)
            if (away > distance) {
                farthest = index
                distance = away
            }
        }
        if (farthest >= 0) {
            kept[farthest] = true
            spans.addLast(first to farthest)
            spans.addLast(farthest to last)
        }
    }
    return points.filterIndexed { index, _ -> kept[index] }
}

private fun distanceToSegment(
    point: Coordinates,
    start: Coordinates,
    end: Coordinates,
    narrowing: Double,
): Double {
    val x = (point.longitude - start.longitude) * narrowing
    val y = point.latitude - start.latitude
    val dx = (end.longitude - start.longitude) * narrowing
    val dy = end.latitude - start.latitude
    val length = dx * dx + dy * dy
    if (length == 0.0) return hypot(x, y)
    val along = ((x * dx + y * dy) / length).coerceIn(0.0, 1.0)
    return hypot(x - along * dx, y - along * dy)
}
