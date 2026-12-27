package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.background.BackgroundWorker
import org.springframework.stereotype.Component

/** Forgets the old operations of Google Contacts every day, even when nothing changes. */
@Component
class ContactSyncCleaning(
    private val history: ContactSyncHistory,
) : BackgroundWorker {
    override val work = BackgroundWork.DAILY

    override fun run() = history.forgetOld()
}
