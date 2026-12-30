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

/** Who calls `/tasks`: each has a service account of its own, and asks for nothing that is meant for the other. */
enum class TaskCaller {
    /** The Cloud Tasks queue. */
    QUEUE,

    /** The nightly job (backup/backup.sh). */
    NIGHTLY_JOB,
}

/** Tells whether a call to `/tasks` comes from this instance: its Cloud Tasks queue, or its nightly job. */
fun interface TaskTokenCheck {
    /** Whether [idToken] is valid, issued by Google for the back end to the service account of [caller]. */
    fun allows(
        idToken: String,
        caller: TaskCaller,
    ): Boolean

    /** Like [allows], for the token of an [authorization] header, which must be there. */
    fun allowsHeader(
        authorization: String?,
        caller: TaskCaller,
    ): Boolean {
        val idToken = authorization?.removePrefix(BEARER)?.takeIf { it != authorization }
        return idToken != null && allows(idToken, caller)
    }

    private companion object {
        const val BEARER = "Bearer "
    }
}

/** Checks the ID token with Google's own library: signature, issuer, expiry, audience, then the service account. */
class GoogleTaskTokenCheck(
    private val verifier: GoogleIdTokenVerifier,
    private val tasksAccount: String,
    private val nightlyAccount: String?,
) : TaskTokenCheck {
    override fun allows(
        idToken: String,
        caller: TaskCaller,
    ): Boolean {
        val account =
            when (caller) {
                TaskCaller.QUEUE -> tasksAccount
                TaskCaller.NIGHTLY_JOB -> nightlyAccount
            }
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
        val kind = BackgroundWork.ofPath(work)
        return when {
            // Without a queue, locally, there are no tasks.
            tokenCheck == null || kind == null -> {
                ResponseEntity.notFound().build()
            }

            !tokenCheck.allowsHeader(authorization, kind.caller) -> {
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
}
