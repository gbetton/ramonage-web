package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.background.BackgroundWorker
import org.springframework.session.jdbc.JdbcIndexedSessionRepository
import org.springframework.stereotype.Component

/** Deletes the expired sessions every day, even when nobody uses the app. */
@Component
class SessionCleaning(
    private val sessions: JdbcIndexedSessionRepository,
) : BackgroundWorker {
    override val work = BackgroundWork.DAILY

    override fun run() = sessions.cleanUpExpiredSessions()
}
