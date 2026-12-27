package com.gbetton.ramonage.feature.contacts

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import java.time.Instant
import java.util.UUID

/** The links to the Google contacts, in memory. */
class InMemoryGoogleContactLinks : GoogleContactLinks {
    val links = mutableMapOf<UUID, String>()

    override fun find(customerId: UUID): String? = links[customerId]

    override fun all(): Map<UUID, String> = links.toMap()

    override fun customerOf(resourceName: String): UUID? = links.entries.firstOrNull { it.value == resourceName }?.key

    override fun save(
        customerId: UUID,
        resourceName: String,
    ) {
        links[customerId] = resourceName
    }

    override fun delete(customerId: UUID) {
        links.remove(customerId)
    }
}

/** The history of the synchronization, in memory. */
class InMemoryContactSyncHistory : ContactSyncHistory {
    val operations = mutableListOf<SyncOperation>()

    override fun add(
        change: SentChange,
        failure: SyncFailureReason?,
    ) {
        val latest = operations.lastOrNull { it.customerId == change.customerId }
        // A failure sent again: replaced, as the database does.
        if (latest?.failure != null && latest.action == change.action && latest.changeId == change.changeId) {
            operations[operations.indexOf(latest)] =
                latest.copy(customerName = change.customerName, failure = failure, doneBy = change.by)
            return
        }
        operations +=
            SyncOperation(
                operations.size + 1L,
                change.customerId,
                change.customerName,
                change.action,
                failure,
                change.by,
                Instant.now(),
                change.changeId,
            )
    }

    override fun forgetOld() = error("Only the database forgets the old operations")

    override fun last(customerId: UUID): SyncOperation? = operations.lastOrNull { it.customerId == customerId }

    override fun lastSuccess(): Instant? = operations.filter { it.failure == null }.maxOfOrNull { it.doneAt }
}

@TestConfiguration
class InMemoryContactSyncHistoryConfig {
    @Bean
    fun contactSyncHistory(): ContactSyncHistory = InMemoryContactSyncHistory()
}
