package com.gbetton.ramonage.feature.retention

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.background.BackgroundWorker
import com.gbetton.ramonage.feature.background.runAll
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerStore
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** Deletes a customer if they are inactive, like an administrator would: see [CustomerBook.delete]. */
@Component
class InactiveCustomerDeletion(
    private val inactive: InactiveCustomerStore,
    private val store: CustomerStore,
    private val customers: CustomerBook,
) {
    /**
     * Returns whether the customer was deleted: not when they are gone, or active again since they were found. They are
     * locked first, so that an appointment added meanwhile waits.
     */
    @Transactional
    fun delete(id: UUID): Boolean {
        if (store.findToChange(id) == null || !inactive.isInactive(id)) return false
        customers.delete(id, by = Author.Automatic)
        return true
    }
}

/** Deletes the inactive customers daily, each in its own transaction: one that fails does not stop the others. */
@Component
class InactiveCustomerCleaning(
    private val inactive: InactiveCustomerStore,
    private val deletion: InactiveCustomerDeletion,
) : BackgroundWorker {
    override val work = BackgroundWork.DAILY

    override fun run() {
        var deleted = 0
        try {
            runAll(inactive.findInactive().map { id -> { if (deletion.delete(id)) deleted++ } })
        } finally {
            if (deleted > 0) log.info("Inactive customers deleted: {}", deleted)
        }
    }

    private companion object {
        val log = LoggerFactory.getLogger(InactiveCustomerCleaning::class.java)
    }
}
