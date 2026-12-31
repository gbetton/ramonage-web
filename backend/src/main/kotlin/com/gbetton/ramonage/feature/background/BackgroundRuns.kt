package com.gbetton.ramonage.feature.background

import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Component
import java.sql.Connection
import javax.sql.DataSource

/** Runs the workers of a kind of work, never two runs of a kind at once. */
fun interface BackgroundRuns {
    /**
     * Runs the workers of [work] and returns true, or returns false at once when another run of it goes on. A worker
     * that fails does not stop the others: throws its failure once they have all run.
     */
    fun runAlone(work: BackgroundWork): Boolean
}

/**
 * Holds a PostgreSQL advisory lock for the time of a run, on a connection of its own, so that no other run of the
 * same work starts meanwhile, even in another back end: Cloud Tasks may call again while a long run goes on, such as
 * when its deadline passes. The lock goes with the connection if the back end stops.
 */
@Component
class PostgresBackgroundRuns(
    private val dataSource: DataSource,
    private val workers: ObjectProvider<BackgroundWorker>,
) : BackgroundRuns {
    override fun runAlone(work: BackgroundWork): Boolean =
        dataSource.connection.use { connection ->
            val key = "background-work:${work.path}"
            val locked = connection.call("SELECT pg_try_advisory_lock(hashtext(?))", key)
            if (locked) connection.whileLocked(key) { run(work) }
            locked
        }

    private fun run(work: BackgroundWork) {
        runAll(
            workers
                .orderedStream()
                .filter { it.work == work }
                .toList()
                .map { it::run },
        )
    }

    private fun Connection.whileLocked(
        key: String,
        block: () -> Unit,
    ) {
        try {
            block()
        } finally {
            call("SELECT pg_advisory_unlock(hashtext(?))", key)
        }
    }

    private fun Connection.call(
        sql: String,
        key: String,
    ): Boolean =
        prepareStatement(sql).use { statement ->
            statement.setString(1, key)
            statement.executeQuery().use { it.next() && it.getBoolean(1) }
        }
}
