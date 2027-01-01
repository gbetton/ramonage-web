package com.gbetton.ramonage.feature.history

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import java.time.Instant
import java.util.UUID

/** The history of the changes, in memory, with what became of those sent to Google Contacts, by change id. */
class InMemoryChangeLog : ChangeLog {
    val changes = mutableListOf<Change>()
    val syncs = mutableMapOf<Long, SyncResult>()

    /** The changes, by id, that wait to be sent again. */
    val retrying = mutableSetOf<Long>()

    /** The filter of the last read: the in-memory history does not apply it. */
    var lastFilter: HistoryFilter? = null

    override fun add(change: Change): Long {
        changes += change
        return changes.size.toLong()
    }

    override fun find(id: Long): Change? = changes.getOrNull(id.toInt() - 1)

    override fun forgetNameOf(customerId: UUID) {
        changes.replaceAll { if (it.customerId == customerId) it.copy(customerName = FORGOTTEN_NAME) else it }
    }

    override fun forgetOld() = error("Only the database forgets the old changes")

    override fun latest(
        limit: Int,
        filter: HistoryFilter,
    ): List<HistoryEntry> {
        lastFilter = filter
        return changes
            .mapIndexed {
                index,
                change,
                ->
                HistoryEntry("change-${index + 1}", change, Instant.now(), syncs[index + 1L], index + 1L in retrying)
            }.reversed()
            .take(limit)
    }

    override fun suggestions() =
        HistorySuggestions(
            customers =
                changes
                    .map { it.customerName }
                    .filter { it != FORGOTTEN_NAME }
                    .distinct()
                    .sorted(),
            customersDeleted = changes.any { it.isOfDeletedCustomer },
            admins = changes.map { it.by }.distinct().sorted(),
        )
}

@TestConfiguration
class InMemoryChangeLogConfig {
    @Bean
    fun changeLog(): ChangeLog = InMemoryChangeLog()
}
