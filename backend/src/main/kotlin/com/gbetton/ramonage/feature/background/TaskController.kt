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

/** Tells whether a call to `/tasks` comes from the Cloud Tasks queue of this instance. */
fun interface TaskTokenCheck {
    /** Whether [idToken] is valid, issued by Google for the back end, to the service account of the tasks. */
    fun isFromQueue(idToken: String): Boolean
}

/** Checks the ID token with Google's own library: signature, issuer, expiry, audience, then the service account. */
class GoogleTaskTokenCheck(
    private val verifier: GoogleIdTokenVerifier,
    private val serviceAccount: String,
) : TaskTokenCheck {
    override fun isFromQueue(idToken: String): Boolean {
        val token =
            // A token that is not even a JWT is just not valid.
            @Suppress("SwallowedException")
            try {
                GoogleIdToken.parse(verifier.jsonFactory, idToken)
            } catch (e: IOException) {
                null
            } catch (e: IllegalArgumentException) {
                null
            } ?: return false
        // An IOException of the verifier, Google's keys out of reach, fails the call: Cloud Tasks tries again.
        return verifier.verify(token) && token.payload.email == serviceAccount && token.payload.emailVerified == true
    }
}

/**
 * Where the tasks of the Cloud Tasks queue do the work, on Cloud Run only: the back end is reachable there by
 * anyone, so a call without the queue's ID token is refused. Answers once the work is done, so that Cloud Run keeps
 * the back end running meanwhile; a failure makes Cloud Tasks try again later.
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
            tokenCheck == null -> {
                ResponseEntity.notFound().build()
            }

            idToken == null || !tokenCheck.isFromQueue(idToken) -> {
                ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
            }

            kind == null -> {
                ResponseEntity.notFound().build()
            }

            // Another run of the work goes on: Cloud Tasks tries again later, and that run then does what is left.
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
