package com.gbetton.ramonage.feature.customeraccount

import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.background.BackgroundWorker
import com.gbetton.ramonage.feature.customer.CustomerChanged
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/** Has an account go with the address it was opened with: the customer opens it again with the new one. */
@Component
class CustomerAccountAddress(
    private val accounts: CustomerAccountStore,
) {
    /** In the transaction of the change, so that the account of a previous address is never seen. */
    @EventListener
    fun follow(event: CustomerChanged) {
        if (event.change == CustomerChanged.Change.UPDATED) {
            accounts.forgetOtherAddresses(event.customer.id, event.customer.fields.email)
        }
    }
}

/** Deletes the expired links every day: they already work no more. */
@Component
class CustomerLinkCleaning(
    private val accounts: CustomerAccountStore,
) : BackgroundWorker {
    override val work = BackgroundWork.DAILY

    override fun run() = accounts.deleteExpiredLinks()
}
