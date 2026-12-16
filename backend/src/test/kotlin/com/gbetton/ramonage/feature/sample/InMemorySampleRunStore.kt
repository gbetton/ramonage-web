package com.gbetton.ramonage.feature.sample

import java.time.Instant
import java.util.UUID

/** Generations kept in memory, for the tests without a database. */
class InMemorySampleRunStore : SampleRunStore {
    val runs = mutableListOf<SampleRun>()
    private var clock = Instant.parse("2026-12-16T09:00:00Z")

    override fun add(
        request: SampleRequest,
        by: String,
    ): SampleRun {
        clock = clock.plusSeconds(60)
        val run = SampleRun(UUID.randomUUID(), request, clock, by, SampleRunState.PENDING, 0, 0, null)
        runs += run
        return run
    }

    override fun latest(limit: Int) = runs.sortedByDescending { it.requestedAt }.take(limit)

    override fun start(): SampleRun? {
        val next = runs.filter { it.state == SampleRunState.PENDING }.minByOrNull { it.requestedAt } ?: return null
        return replace(next.id) { it.copy(state = SampleRunState.RUNNING) }
    }

    override fun added(
        id: UUID,
        customers: Int,
        appointments: Int,
    ) {
        replace(id) {
            it.copy(
                customersAdded = it.customersAdded + customers,
                appointmentsAdded =
                    it.appointmentsAdded + appointments,
            )
        }
    }

    override fun customersAdded() = runs.sumOf { it.customersAdded }

    override fun finish(
        id: UUID,
        failure: SampleRunFailure?,
    ) {
        replace(id) {
            it.copy(state = if (failure == null) SampleRunState.DONE else SampleRunState.FAILED, failure = failure)
        }
    }

    override fun interruptRunning(): Int {
        val running = runs.filter { it.state == SampleRunState.RUNNING }
        running.forEach { finish(it.id, SampleRunFailure.INTERRUPTED) }
        return running.size
    }

    fun find(id: UUID) = runs.single { it.id == id }

    private fun replace(
        id: UUID,
        change: (SampleRun) -> SampleRun,
    ): SampleRun {
        val index = runs.indexOfFirst { it.id == id }
        runs[index] = change(runs[index])
        return runs[index]
    }
}
