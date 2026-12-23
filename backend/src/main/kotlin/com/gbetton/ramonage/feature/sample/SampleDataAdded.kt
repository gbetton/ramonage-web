package com.gbetton.ramonage.feature.sample

/** Published once the sample data of a local test instance replaced the one before, in the same transaction. */
data class SampleDataAdded(
    val appointments: List<SampleAppointment>,
    /** The administrator the sample data is added for. */
    val by: String,
)
