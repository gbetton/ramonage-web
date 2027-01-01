package com.gbetton.ramonage.feature.history

import com.gbetton.ramonage.api.HistoryApi
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import com.gbetton.ramonage.api.model.HistoryEntry as ApiEntry
import com.gbetton.ramonage.api.model.HistorySuggestions as ApiSuggestions

@RestController
@RequestMapping("/api")
class HistoryController(
    private val changes: ChangeLog,
) : HistoryApi {
    override fun getHistory(
        from: LocalDate?,
        to: LocalDate?,
        subject: String?,
        customer: String?,
        customerDeleted: Boolean?,
        action: String?,
        sync: String?,
        by: String?,
    ): ResponseEntity<List<ApiEntry>> {
        val filter =
            HistoryFilter(
                from = from?.atStartOfDay(FRANCE)?.toInstant(),
                until = to?.plusDays(1)?.atStartOfDay(FRANCE)?.toInstant(),
                subject = subject?.let { value -> ChangeSubject.entries.parsed(value) { it.value } },
                customer = customer?.trim()?.takeIf { it.isNotEmpty() },
                customerDeleted = customerDeleted == true,
                action = action?.let { value -> ActionFilter.entries.parsed(value) { it.name.lowercase() } },
                sync = sync?.let { value -> SyncFilter.entries.parsed(value) { it.name.lowercase() } },
                by = by?.trim()?.takeIf { it.isNotEmpty() },
            )
        return ResponseEntity.ok(changes.latest(LATEST, filter).map { it.toApi() })
    }

    override fun getHistorySuggestions(): ResponseEntity<ApiSuggestions> {
        val suggestions = changes.suggestions()
        return ResponseEntity.ok(
            ApiSuggestions(
                customers = suggestions.customers,
                customersDeleted = suggestions.customersDeleted,
                admins = suggestions.admins,
            ),
        )
    }

    @ExceptionHandler(InvalidHistoryFilterException::class)
    fun invalid(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()

    /** The entry named [value] in the API, which the generated interface reads as text. */
    private fun <T> List<T>.parsed(
        value: String,
        name: (T) -> String,
    ): T = firstOrNull { name(it) == value } ?: throw InvalidHistoryFilterException(value)

    private fun HistoryEntry.toApi() =
        ApiEntry(
            id = id,
            subject = ApiEntry.Subject.entries.single { it.value == change.subject.value },
            customerName = change.customerName,
            customerDeleted = true.takeIf { change.isOfDeletedCustomer },
            action = ApiEntry.Action.entries.single { it.value == change.action.value },
            changedFields =
                change.changedFields.map { field ->
                    ApiEntry.ChangedFields.entries.single { it.value == field.value }
                },
            startsAt = change.time?.startsAt?.atOffset(ZoneOffset.UTC),
            durationMinutes = change.time?.durationMinutes,
            previousStartsAt = change.previousTime?.startsAt?.atOffset(ZoneOffset.UTC),
            previousDurationMinutes = change.previousTime?.durationMinutes,
            sync =
                when (sync) {
                    SyncResult.SUCCEEDED -> ApiEntry.Sync.SUCCEEDED
                    SyncResult.FAILED -> ApiEntry.Sync.FAILED
                    null -> null
                },
            appointmentId = change.recordId.takeIf { change.subject == ChangeSubject.APPOINTMENT },
            retrying = true.takeIf { retrying },
            doneBy = change.by,
            doneAt = doneAt.atOffset(ZoneOffset.UTC),
        )

    private companion object {
        const val LATEST = 50

        // The users' time zone, which decides what a day is.
        val FRANCE: ZoneId = ZoneId.of("Europe/Paris")
    }
}

class InvalidHistoryFilterException(
    value: String,
) : RuntimeException("Not a valid filter: $value")
