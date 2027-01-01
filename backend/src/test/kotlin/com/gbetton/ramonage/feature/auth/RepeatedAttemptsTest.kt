package com.gbetton.ramonage.feature.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.context.ApplicationEventPublisher
import org.springframework.mock.web.MockHttpServletRequest
import java.time.Duration

class RepeatedAttemptsTest {
    private val told = mutableListOf<Any>()
    private var failing = false
    private val events =
        ApplicationEventPublisher { event ->
            check(!failing) { "The database is down" }
            told += event
        }
    private val limit = ClientLimit(LimitedAttempt.CALLBACK_REQUEST, max = 2, PERIOD, RepeatedAttempts(events))

    private fun attempt() = limit.allow(MockHttpServletRequest().apply { remoteAddr = "203.0.113.24" })

    @Test
    fun `still refuses the attempts when they cannot be told, then tells of them once it works again`() {
        failing = true
        repeat(2) { assertTrue(attempt()) }
        repeat(4) { assertFalse(attempt()) }

        failing = false
        repeat(3) { assertFalse(attempt()) }

        assertEquals(
            listOf<Any>(AttemptsRepeated(LimitedAttempt.CALLBACK_REQUEST, "203.0.113.24", customerId = null)),
            told,
        )
    }

    private companion object {
        val PERIOD: Duration = Duration.ofHours(1)
    }
}
