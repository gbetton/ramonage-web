package com.gbetton.ramonage.feature.services

/** A kind of service of the company, as stored and exposed by the API. */
enum class ServiceKind(
    val value: String,
) {
    CHIMNEY_SWEEPING("chimney-sweeping"),
    ROOF_CLEANING("roof-cleaning"),
    ;

    companion object {
        /** The kind of service stored or sent as [value]. */
        fun of(value: String): ServiceKind = entries.find { it.value == value } ?: throw UnknownServiceException(value)
    }
}

class UnknownServiceException(
    value: String,
) : IllegalArgumentException("Unknown kind of service: $value")
