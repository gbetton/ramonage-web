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
        customerId: UUID,
        customerName: String,
        action: SyncAction,
        failure: SyncFailureReason?,
        by: String,
    ) {
        operations += SyncOperation(operations.size + 1L, customerId, customerName, action, failure, by, Instant.now())
    }

    override fun latest(limit: Int): List<SyncOperation> = operations.reversed().take(limit)

    override fun last(customerId: UUID): SyncOperation? = operations.lastOrNull { it.customerId == customerId }

    override fun lastSuccess(): Instant? = operations.filter { it.failure == null }.maxOfOrNull { it.doneAt }

    override fun failingCustomers(since: Instant): List<String> =
        operations
            .filter { it.doneAt >= since }
            .reversed()
            .distinctBy { it.customerId }
            .filter { it.failure != null }
            .map { it.customerName }
}

@TestConfiguration
class InMemoryContactSyncHistoryConfig {
    @Bean
    fun contactSyncHistory(): ContactSyncHistory = InMemoryContactSyncHistory()
}
