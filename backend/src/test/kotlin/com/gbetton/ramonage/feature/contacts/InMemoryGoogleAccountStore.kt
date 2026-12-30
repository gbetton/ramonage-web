package com.gbetton.ramonage.feature.contacts

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import java.time.Instant

/** Keeps the connected account in memory, for the tests that do not need a database. */
class InMemoryGoogleAccountStore : GoogleAccountStore {
    var account: ConnectedAccount? = null

    override fun find(): ConnectedAccount? = account

    override fun save(
        email: String,
        refreshToken: String,
        by: String,
    ): ConnectedAccount =
        ConnectedAccount(
            email,
            refreshToken,
            by,
            Instant.now(),
            calendarGranted = true,
            emailGranted = true,
            driveGranted = true,
        ).also { account = it }

    override fun delete(account: ConnectedAccount) {
        if (this.account == account) this.account = null
    }
}

@TestConfiguration
class InMemoryGoogleAccountStoreConfig {
    @Bean
    fun googleAccountStore(): GoogleAccountStore = InMemoryGoogleAccountStore()
}
