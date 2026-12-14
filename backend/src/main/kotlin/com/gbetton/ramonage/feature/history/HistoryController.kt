package com.gbetton.ramonage.feature.history

import com.gbetton.ramonage.api.HistoryApi
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.ZoneOffset
import com.gbetton.ramonage.api.model.HistoryEntry as ApiEntry

@RestController
@RequestMapping("/api")
class HistoryController(
    private val changes: ChangeLog,
) : HistoryApi {
    override fun getHistory(): ResponseEntity<List<ApiEntry>> =
        ResponseEntity.ok(changes.latest(LATEST).map { it.toApi() })

    private fun HistoryEntry.toApi() =
        ApiEntry(
            id = id,
            subject = ApiEntry.Subject.entries.single { it.value == change.subject.value },
            customerName = change.customerName,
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
            doneBy = change.by,
            doneAt = doneAt.atOffset(ZoneOffset.UTC),
        )

    private companion object {
        const val LATEST = 50
    }
}
