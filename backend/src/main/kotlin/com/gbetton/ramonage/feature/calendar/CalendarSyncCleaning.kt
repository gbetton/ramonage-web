package com.gbetton.ramonage.feature.calendar

import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.background.BackgroundWorker
import org.springframework.stereotype.Component

/** Forgets the old operations of Google Calendar every day, even when nothing changes. */
@Component
class CalendarSyncCleaning(
    private val history: CalendarSyncHistory,
) : BackgroundWorker {
    override val work = BackgroundWork.DAILY

    override fun run() = history.forgetOld()
}
