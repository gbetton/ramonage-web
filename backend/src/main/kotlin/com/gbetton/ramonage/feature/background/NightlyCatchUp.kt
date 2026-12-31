package com.gbetton.ramonage.feature.background

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component

/**
 * Asks every night for all that waits: when Cloud Tasks could not be reached, the work that it did not take is done
 * even if nobody uses the app and the back end does not start again. Only with a queue: locally, the daily work is
 * done at the start, which has just asked for the same.
 */
@Component
@ConditionalOnProperty("ramonage.background.cloud-tasks.queue")
class NightlyCatchUp(
    private val catchUp: BackgroundCatchUp,
) : BackgroundWorker {
    override val work = BackgroundWork.DAILY

    override fun run() = catchUp.askForAll()
}
