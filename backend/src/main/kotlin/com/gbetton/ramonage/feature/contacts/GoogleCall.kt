package com.gbetton.ramonage.feature.contacts

import org.springframework.http.HttpStatus
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestClientResponseException

/** Runs a request to a Google API: every failure is a [SyncFailure] with its reason. */
internal fun <T> callGoogle(request: () -> T): T =
    try {
        request()
    } catch (error: RestClientResponseException) {
        throw SyncFailure(error.reason(), error)
    } catch (error: RestClientException) {
        throw SyncFailure(SyncFailureReason.GOOGLE_UNAVAILABLE, error)
    }

private fun RestClientResponseException.reason(): SyncFailureReason =
    when {
        statusCode.isSameCodeAs(HttpStatus.UNAUTHORIZED) -> SyncFailureReason.ACCESS_REVOKED
        statusCode.is5xxServerError || isRateLimit() -> SyncFailureReason.GOOGLE_UNAVAILABLE
        else -> SyncFailureReason.GOOGLE_REFUSED
    }

/** Too many requests: Google answers 429, or 403 with one of the [RATE_LIMIT_REASONS]. */
private fun RestClientResponseException.isRateLimit(): Boolean =
    statusCode.isSameCodeAs(HttpStatus.TOO_MANY_REQUESTS) ||
        (
            statusCode.isSameCodeAs(HttpStatus.FORBIDDEN) &&
                RATE_LIMIT_REASONS.any { responseBodyAsString.contains(it, ignoreCase = true) }
        )

// The first also finds userRateLimitExceeded; the second is the usage limit of a calendar, reached for a while.
private val RATE_LIMIT_REASONS = listOf("rateLimitExceeded", "quotaExceeded")
