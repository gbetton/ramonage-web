package com.gbetton.ramonage.feature.calendar

import com.gbetton.ramonage.api.CalendarSyncApi
import com.gbetton.ramonage.feature.auth.signedInAdmin
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api")
class CalendarSyncController(
    private val queue: CalendarSyncQueue,
    private val history: CalendarSyncHistory,
) : CalendarSyncApi {
    override fun retryCalendarSync(id: UUID): ResponseEntity<Unit> {
        if (!history.hasFailed(id)) return ResponseEntity.notFound().build()
        // Every request that reaches this controller is signed in, checked by SecurityConfig.
        queue.retry(id, checkNotNull(signedInAdmin()?.email))
        return ResponseEntity.accepted().build()
    }
}
