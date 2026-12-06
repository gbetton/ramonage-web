package com.gbetton.ramonage.feature.route

/** Route settings kept in memory, for the tests without a database. */
class InMemoryRouteSettingsStore : RouteSettingsStore {
    val departures = mutableMapOf<String, Departure>()

    override fun find(email: String) = departures[email]

    override fun save(
        email: String,
        departure: Departure?,
    ) {
        if (departure == null) departures.remove(email) else departures[email] = departure
    }
}
