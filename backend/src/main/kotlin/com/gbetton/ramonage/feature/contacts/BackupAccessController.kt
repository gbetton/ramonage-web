package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.feature.background.TaskCaller
import com.gbetton.ramonage.feature.background.TaskTokenCheck
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RestController
import java.time.Instant

/** What the nightly job needs to write to Google Drive, until [expiresAt], about an hour later. */
data class BackupAccess(
    val accessToken: String,
    val expiresAt: Instant,
)

/**
 * Where the nightly job (backup/backup.sh) gets a temporary access to Google Drive, on Cloud Run only: the lasting
 * access, and the key that encrypts it, never leave the back end. Anyone reaches this address, so a call without an ID
 * token of the job's own service account is refused.
 */
@RestController
class BackupAccessController(
    private val check: ObjectProvider<TaskTokenCheck>,
    private val tokens: GoogleAccessTokens,
) {
    @PostMapping("/tasks/backup-access")
    fun give(
        @RequestHeader(HttpHeaders.AUTHORIZATION, required = false) authorization: String?,
    ): ResponseEntity<BackupAccess> {
        val tokenCheck = check.ifAvailable
        return when {
            // Without a queue, locally, there is no nightly job.
            tokenCheck == null -> {
                ResponseEntity.notFound().build()
            }

            !tokenCheck.allowsHeader(authorization, TaskCaller.NIGHTLY_JOB) -> {
                ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
            }

            else -> {
                access()
            }
        }
    }

    private fun access(): ResponseEntity<BackupAccess> =
        try {
            ResponseEntity.ok(tokens.forBackups().let { BackupAccess(it.value, it.expiresAt) })
        } catch (error: SyncFailure) {
            log.warn("No access to Google Drive for the backup: {}", error.reason.value)
            ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build()
        }

    private companion object {
        val log = LoggerFactory.getLogger(BackupAccessController::class.java)
    }
}
