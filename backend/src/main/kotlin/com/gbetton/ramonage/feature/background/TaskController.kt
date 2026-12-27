package com.gbetton.ramonage.feature.background

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier
import org.springframework.beans.factory.ObjectProvider
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RestController
import java.io.IOException

/** Tells whether a call to `/tasks` comes from this instance: its Cloud Tasks queue, or its nightly job. */
fun interface TaskTokenCheck {
    /** Whether [idToken] is valid, issued by Google for the back end to the service account that asks for [work]. */
    fun allows(
        idToken: String,
        work: BackgroundWork,
    ): Boolean
}

/**
 * Checks the ID token with Google's own library: signature, issuer, expiry, audience, then the service account. Each
 * account only asks for its own work: the nightly job for the daily one, the tasks for all the others.
 */
class GoogleTaskTokenCheck(
    private val verifier: GoogleIdTokenVerifier,
    private val tasksAccount: String,
    private val nightlyAccount: String?,
) : TaskTokenCheck {
    override fun allows(
        idToken: String,
        work: BackgroundWork,
    ): Boolean {
        val account = if (work == BackgroundWork.DAILY) nightlyAccount else tasksAccount
        val token = parsed(idToken)
        // An IOException of the verifier, Google's keys out of reach, fails the call: it is tried again.
        return account != null &&
            token != null &&
            verifier.verify(token) &&
            token.payload.email == account &&
            token.payload.emailVerified == true
    }

    /** The token, or null for a text that is not even a JWT: it is just not valid. */
    @Suppress("SwallowedException")
    private fun parsed(idToken: String): GoogleIdToken? =
        try {
            GoogleIdToken.parse(verifier.jsonFactory, idToken)
        } catch (e: IOException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
}

/**
 * Where the tasks of the Cloud Tasks queue do the work, and the nightly job (backup/backup.sh) the daily one, on Cloud
 * Run only: the back end is reachable there by anyone, so a call without an ID token of theirs is refused. Answers
 * once the work is done, so that Cloud Run keeps the back end running meanwhile; a failure makes the caller try again
 * later.
 */
@RestController
class TaskController(
    private val check: ObjectProvider<TaskTokenCheck>,
    private val runs: BackgroundRuns,
) {
    @PostMapping("/tasks/{work}")
    fun run(
        @PathVariable work: String,
        @RequestHeader(HttpHeaders.AUTHORIZATION, required = false) authorization: String?,
    ): ResponseEntity<Void> {
        val tokenCheck = check.ifAvailable
        val idToken = authorization?.removePrefix(BEARER)?.takeIf { it != authorization }
        val kind = BackgroundWork.ofPath(work)
        return when {
            // Without a queue, locally, there are no tasks.
            tokenCheck == null || kind == null -> {
                ResponseEntity.notFound().build()
            }

            idToken == null || !tokenCheck.allows(idToken, kind) -> {
                ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
            }

            // Another run of the work goes on: the caller tries again later, and that run then does what is left.
            !runs.runAlone(kind) -> {
                ResponseEntity.status(HttpStatus.CONFLICT).build()
            }

            else -> {
                ResponseEntity.noContent().build()
            }
        }
    }

    private companion object {
        const val BEARER = "Bearer "
    }
}
