package com.gbetton.ramonage.feature.history

import com.gbetton.ramonage.common.Author
import java.time.Instant
import java.time.Period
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

    /** What an appointment is for. */
    SERVICES("services"),
}

/** When an appointment takes place. */
data class AppointmentTime(
    val startsAt: Instant,
    val durationMinutes: Int,
)

/** What the history holds in place of the name of a deleted customer. */
const val FORGOTTEN_NAME = ""

/** A creation, change or deletion of a customer or an appointment. */
data class Change(
    val subject: ChangeSubject,
    /** The customer or the appointment. */
    val recordId: UUID,
    /** Whom the change is about, or null for an older one whose customer is not known. */
    val customerId: UUID?,
    /** The name of the customer at the time of the change, or [FORGOTTEN_NAME] once the customer is deleted. */
    val customerName: String,
    val action: ChangeAction,
    /** The fields that an update changed. */
    val changedFields: Set<ChangedField> = emptySet(),
    /** When an appointment takes place: after an update, or before a deletion. */
    val time: AppointmentTime? = null,
    /** When an updated appointment took place before. */
    val previousTime: AppointmentTime? = null,
    /** Who made the change, as [Author.recorded]. */
    val by: String,
) {
    /** Whether the name is forgotten with its customer, rather than for an older change whose customer is not known. */
    val isOfDeletedCustomer: Boolean get() = customerName == FORGOTTEN_NAME && customerId != null
}

/** What became of a customer change sent to Google Contacts, or of an appointment sent to Google Calendar. */
enum class SyncResult { SUCCEEDED, FAILED }

/**
 * A line of the history: a change, or a customer sent to Google Contacts without one, such as when the account was
 * connected, or an appointment that could not be sent to Google Calendar without one.
 */
data class HistoryEntry(
    /** Unique among the entries. */
    val id: String,
    val change: Change,
    val doneAt: Instant,
    /** The latest attempt to send the change to Google, or null if there is none. */
    val sync: SyncResult?,
    /** Whether an appointment that failed waits to be sent again. */
    val retrying: Boolean = false,
)

/** What a filter of the history keeps of the actions: an update that moved an appointment is a [MOVE]. */
enum class ActionFilter { CREATE, UPDATE, MOVE, DELETE }

/** What a filter of the history keeps of the synchronizations: [NONE] for a change not sent to Google. */
enum class SyncFilter { SUCCEEDED, FAILED, NONE }

/** The entries of the history to keep: each criterion given narrows them; the texts match a part, ignoring the case. */
data class HistoryFilter(
    /** Included. */
    val from: Instant? = null,
    /** Excluded. */
    val until: Instant? = null,
    val subject: ChangeSubject? = null,
    val customer: String? = null,
    /** Only the changes of the customers deleted since: see [Change.isOfDeletedCustomer]. */
    val customerDeleted: Boolean = false,
    val action: ActionFilter? = null,
    val sync: SyncFilter? = null,
    val by: String? = null,
)

/** The customers and the administrators named in the history, sorted, for the filters to suggest. */
data class HistorySuggestions(
    val customers: List<String>,
    /** Whether there are changes of customers deleted since. */
    val customersDeleted: Boolean,
    val admins: List<String>,
)

/** The history of the changes made to the customers and the appointments. */
interface ChangeLog {
    /** Keeps a change, and returns its id. */
    fun add(change: Change): Long

    /** The change of this [id], or null once forgotten. */
    fun find(id: Long): Change?

    /**
     * Forgets the name of a customer, in the changes and in what was sent to Google. Called once they are deleted, in
     * the same transaction: what was written about them meanwhile is then there too.
     */
    fun forgetNameOf(customerId: UUID)

    /** Forgets the changes older than [RETENTION]. */
    fun forgetOld()

    /** The [limit] latest entries that [filter] keeps, the latest first. */
    fun latest(
        limit: Int,
        filter: HistoryFilter = HistoryFilter(),
    ): List<HistoryEntry>

    fun suggestions(): HistorySuggestions

    companion object {
        /** How long a change is kept, and its synchronization with Google shown with it: see docs/PERSONAL_DATA.md. */
        val RETENTION: Period = Period.ofMonths(6)
    }
}
