package com.gbetton.ramonage.feature.callback

import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.background.BackgroundWorker
import org.springframework.stereotype.Component

/** Deletes the old callback requests every day, even when nobody uses the app. */
@Component
class CallbackRequestCleaning(
    private val requests: CallbackRequestStore,
) : BackgroundWorker {
    override val work = BackgroundWork.DAILY

    override fun run() = requests.deleteOld()
}
