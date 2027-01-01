package com.gbetton.ramonage.feature.alert

import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.background.BackgroundWorker
import org.springframework.stereotype.Component

/** Deletes the old alerts every day, with the IP addresses that they hold. */
@Component
class AttemptAlertCleaning(
    private val alerts: AttemptAlertStore,
) : BackgroundWorker {
    override val work = BackgroundWork.DAILY

    override fun run() = alerts.deleteOld()
}
