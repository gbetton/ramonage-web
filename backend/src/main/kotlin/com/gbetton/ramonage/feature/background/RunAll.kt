package com.gbetton.ramonage.feature.background

/**
 * Runs all the [steps] in order: one that fails does not stop the others. Throws the first failure once they have all
 * run, with the others attached. An interruption or an error of the JVM ends everything at once.
 */
internal fun runAll(steps: List<() -> Unit>) {
    val failures = steps.mapNotNull { failureOf(it) }
    val first = failures.firstOrNull() ?: return
    failures.drop(1).forEach { first.addSuppressed(it) }
    throw first
}

private fun failureOf(step: () -> Unit): Exception? =
    try {
        step()
        null
    } catch (interruption: InterruptedException) {
        throw interruption
    } catch (
        // Anything, such as the database being down: thrown again once the other steps have run.
        @Suppress("TooGenericExceptionCaught") error: Exception,
    ) {
        error
    }
