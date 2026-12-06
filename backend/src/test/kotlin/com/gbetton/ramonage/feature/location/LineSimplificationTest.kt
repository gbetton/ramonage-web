package com.gbetton.ramonage.feature.location

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LineSimplificationTest {
    @Test
    fun `drops the points close to the line, and keeps the turns and both ends`() {
        val start = Coordinates(45.9, 6.1)
        val turn = Coordinates(45.9, 6.2)
        val end = Coordinates(46.0, 6.2)
        val straight = (1..9).map { Coordinates(45.9 + it * 0.000001, 6.1 + it * 0.01) }

        assertEquals(listOf(start, turn, end), simplified(listOf(start) + straight + listOf(turn, end), 0.00005))
    }

    @Test
    fun `keeps a line of two points, and a point away from it`() {
        val start = Coordinates(45.9, 6.1)
        val end = Coordinates(45.9, 6.2)
        val away = Coordinates(45.901, 6.15)

        assertEquals(listOf(start, end), simplified(listOf(start, end), 0.00005))
        assertEquals(listOf(start, away, end), simplified(listOf(start, away, end), 0.00005))
        assertEquals(listOf(start, start), simplified(listOf(start, Coordinates(45.9, 6.1), start), 0.00005))
    }
}
