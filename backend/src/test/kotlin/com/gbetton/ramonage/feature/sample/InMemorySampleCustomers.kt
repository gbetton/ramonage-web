package com.gbetton.ramonage.feature.sample

import java.util.UUID

/** Sample customers kept in memory, for the tests without a database. */
class InMemorySampleCustomers(
    val ids: MutableSet<UUID> = mutableSetOf(),
) : SampleCustomers {
    override fun ids(): Set<UUID> = ids.toSet()

    override fun isSample(id: UUID) = id in ids
}
