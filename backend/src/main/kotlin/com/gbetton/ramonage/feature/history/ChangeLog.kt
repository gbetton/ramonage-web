package com.gbetton.ramonage.feature.history

import java.time.Duration
import java.time.Instant
import java.util.UUID

/** What a change is about, as stored and exposed by the API. */
enum class ChangeSubject(
    val value: String,
) {
    CUSTOMER("customer"),
    APPOINTMENT("appointment"),
}

/** What a change did, as stored and exposed by the API. */
enum class ChangeAction(
    val value: String,
) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
}

/** A field that an update changed, by its name in the API. */
enum class ChangedField(
    val value: String,
) {
    FIRST_NAME("firstName"),
    LAST_NAME("lastName"),
    PHONE("phone"),
    EMAIL("email"),
    ADDRESS("address"),
    NOTES("notes"),
    INSERTS("inserts"),
    FLUE_PIPE("fluePipe"),
    HEATING_SYSTEMS("heatingSystems"),

    /** The customer of an appointment. */
    CUSTOMER("customer"),
    STARTS_AT("startsAt"),
    DURATION_MINUTES("durationMinutes"),
}

/** When an appointment takes place. */
data class AppointmentTime(
    val startsAt: Instant,
    val durationMinutes: Int,
)

/** A creation, change or deletion of a customer or an appointment, by an administrator. */
data class Change(
    val subject: ChangeSubject,
    /** The customer or the appointment. */
    val recordId: UUID,
    /** The name of the customer at the time of the change. */
    val customerName: String,
    val action: ChangeAction,
    /** The fields that an update changed. */
    val changedFields: Set<ChangedField> = emptySet(),
    /** When an appointment takes place: after an update, or before a deletion. */
    val time: AppointmentTime? = null,
    /** When an updated appointment took place before. */
    val previousTime: AppointmentTime? = null,
    val by: String,
)

/** What became of a customer change sent to Google Contacts. */
enum class SyncResult { SUCCEEDED, FAILED }

/**
 * A line of the history: a change, or a customer sent to Google Contacts without one, such as when the account was
 * connected.
 */
data class HistoryEntry(
    /** Unique among the entries. */
    val id: String,
    val change: Change,
    val doneAt: Instant,
    /** The latest attempt to send the change to Google Contacts, or null if there is none. */
    val sync: SyncResult?,
)

/** The history of the changes made to the customers and the appointments. */
interface ChangeLog {
    /** Keeps a change, forgets those older than [RETENTION], and returns the id of the change. */
    fun add(change: Change): Long

    /** The [limit] latest entries, the latest first. */
    fun latest(limit: Int): List<HistoryEntry>

    companion object {
        /**
         * How long a change is kept, and the synchronization with Google Contacts shown with it: they hold the name of
         * a customer, who may have been deleted since.
         */
        val RETENTION: Duration = Duration.ofDays(90)
    }
}
