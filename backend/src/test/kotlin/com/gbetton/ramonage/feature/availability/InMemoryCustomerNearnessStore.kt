package com.gbetton.ramonage.feature.availability

/** A [CustomerNearnessStore] in memory, for tests without a database: it starts with the one of the migration. */
class InMemoryCustomerNearnessStore : CustomerNearnessStore {
    var nearness = CustomerNearness(NearnessTravel.DISTANCE, maximum = 10)
    var updatedBy: String? = null

    override fun find(): CustomerNearness = nearness

    override fun save(
        nearness: CustomerNearness,
        by: String,
    ) {
        this.nearness = nearness
        updatedBy = by
    }
}
