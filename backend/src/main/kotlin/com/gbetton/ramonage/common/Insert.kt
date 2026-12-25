package com.gbetton.ramonage.common

/** An insert type, by its fuel, as stored and exposed by the API. */
enum class Insert(
    val value: String,
) {
    WOOD("wood"),
    GAS("gas"),
    OIL("oil"),
    ;

    companion object {
        /** The insert type stored or sent as [value]. */
        fun of(value: String): Insert =
            entries.find { it.value == value } ?: throw IllegalArgumentException("Unknown insert type: $value")
    }
}
