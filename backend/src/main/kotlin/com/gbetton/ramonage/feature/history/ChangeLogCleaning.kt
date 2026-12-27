package com.gbetton.ramonage.feature.history

import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.background.BackgroundWorker
import org.springframework.stereotype.Component

/** Forgets the old changes every day, even when nothing changes. */
@Component
class ChangeLogCleaning(
    private val history: ChangeLog,
) : BackgroundWorker {
    override val work = BackgroundWork.DAILY

    override fun run() = history.forgetOld()
}
