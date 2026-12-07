package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.api.ContactSyncApi
import com.gbetton.ramonage.api.model.ContactSync
import com.gbetton.ramonage.api.model.ContactSyncOperation
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

@RestController
@RequestMapping("/api")
class ContactSyncController(
    private val accounts: GoogleAccountStore,
    private val properties: GoogleContactsProperties,
    private val history: ContactSyncHistory,
) : ContactSyncApi {
    override fun getContactSync(): ResponseEntity<ContactSync> {
        val account = properties.account.lowercase()
        // An account connected before the configuration changed is not the one to write to.
        val connected = accounts.find()?.takeIf { it.email == account }
        return ResponseEntity.ok(
            ContactSync(
                account = account,
                connected = connected != null,
                connectedBy = connected?.connectedBy,
                connectedAt = connected?.connectedAt?.atOffset(ZoneOffset.UTC),
                lastSuccessAt = history.lastSuccess()?.atOffset(ZoneOffset.UTC),
                operations = history.latest(LATEST).map { it.toApi() },
                failingCustomers = history.failingCustomers(Instant.now().minus(FAILURES_PERIOD)),
            ),
        )
    }

    private fun SyncOperation.toApi() =
        ContactSyncOperation(
            id = id,
            customerId = customerId,
            customerName = customerName,
            action = ContactSyncOperation.Action.entries.single { it.value == action.value },
            failure =
                failure?.let { reason ->
                    ContactSyncOperation.Failure.entries.single { it.value == reason.value }
                },
            doneBy = doneBy,
            doneAt = doneAt.atOffset(ZoneOffset.UTC),
        )

    private companion object {
        const val LATEST = 50
        val FAILURES_PERIOD: Duration = Duration.ofDays(7)
    }
}
