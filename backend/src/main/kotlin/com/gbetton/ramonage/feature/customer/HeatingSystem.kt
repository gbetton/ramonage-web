package com.gbetton.ramonage.feature.customer

/** A heating system, as stored and exposed by the API. */
enum class HeatingSystem(
    val value: String,
) {
    WOOD_STOVE("wood-stove"),
    INSERT("insert"),
    OPEN_FIREPLACE("open-fireplace"),
    OIL_STOVE("oil-stove"),
    OIL_BOILER("oil-boiler"),
    RANGE_COOKER("range-cooker"),
    CESA("cesa"),
    ;

    companion object {
        /** The heating system stored or sent as [value]. */
        fun of(value: String): HeatingSystem =
            entries.find { it.value == value } ?: throw IllegalArgumentException("Unknown heating system: $value")
    }
}
