package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.api.SignInApi
import com.gbetton.ramonage.api.model.CurrentAdmin
import com.gbetton.ramonage.api.model.GoogleCodeSignIn
import com.gbetton.ramonage.api.model.GoogleSignIn
import com.gbetton.ramonage.api.model.SignInRefusal
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.context.request.RequestContextHolder
import org.springframework.web.context.request.ServletRequestAttributes

/**
 * Signs in the Android app with a Google ID token, or with a one-time code exchanged for one: once the token is
 * checked, the account is let in on the same rules as the web sign-in ([AdminOidcUserService]), and gets the same
 * server session, kept by the session cookie. Neither the token nor the code is ever logged or sent back.
 */
@RestController
@RequestMapping("/api")
class GoogleSignInController(
    private val tokens: GoogleIdTokenCheck,
    private val codes: GoogleCodeExchange,
    private val adminOidcUserService: AdminOidcUserService,
) : SignInApi {
    private val sessions = HttpSessionSecurityContextRepository()

    override fun signInWithGoogle(googleSignIn: GoogleSignIn): ResponseEntity<CurrentAdmin> =
        signIn(googleSignIn.idToken)

    override fun signInWithGoogleCode(googleCodeSignIn: GoogleCodeSignIn): ResponseEntity<CurrentAdmin> =
        signIn(codes.idToken(googleCodeSignIn.code) ?: throw InvalidGoogleCodeException())

    private fun signIn(idToken: String): ResponseEntity<CurrentAdmin> {
        val googleUser = tokens.verify(idToken) ?: throw InvalidGoogleIdTokenException()
        val admin = adminOidcUserService.requireAdmin(googleUser)
        openSession(OAuth2AuthenticationToken(admin, admin.authorities, GOOGLE_REGISTRATION))
        return ResponseEntity.ok(CurrentAdmin(email = checkNotNull(admin.email), name = admin.fullName))
    }

    private fun openSession(authentication: OAuth2AuthenticationToken) {
        val attributes = RequestContextHolder.currentRequestAttributes() as ServletRequestAttributes
        val request: HttpServletRequest = attributes.request
        val response: HttpServletResponse = checkNotNull(attributes.response)
        // A new session id once signed in, as for the web sign-in, so that an id known before cannot be reused.
        request.getSession(false)?.let { request.changeSessionId() }
        val context = SecurityContextHolder.createEmptyContext().also { it.authentication = authentication }
        SecurityContextHolder.setContext(context)
        sessions.saveContext(context, request, response)
    }

    @ExceptionHandler(InvalidGoogleIdTokenException::class)
    fun refuseInvalidToken(): ResponseEntity<Unit> {
        log.warn("Refused a sign-in from the app: the Google ID token is not valid")
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
    }

    @ExceptionHandler(InvalidGoogleCodeException::class)
    fun refuseInvalidCode(): ResponseEntity<Unit> {
        log.warn("Refused a sign-in from the app: the Google code is not valid")
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
    }

    @ExceptionHandler
    fun refuseNonAdmin(e: NotAnAdminException): ResponseEntity<SignInRefusal> {
        log.warn("Refused the sign-in of {} from the app: not an administrator", e.email)
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(SignInRefusal(SignInRefusal.Code.NOT_ADMIN))
    }

    @ExceptionHandler
    fun reportGoogleUnreachable(e: GoogleUnreachableException): ResponseEntity<Unit> {
        log.warn("Could not check a sign-in from the app with Google: {}", e.cause?.message)
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build()
    }

    private companion object {
        /** The same client registration as the web sign-in. */
        const val GOOGLE_REGISTRATION = "google"

        val log = LoggerFactory.getLogger(GoogleSignInController::class.java)
    }
}

/** The Google ID token sent by the app is not valid. */
class InvalidGoogleIdTokenException : RuntimeException("The Google ID token is not valid")

/** The one-time Google code sent by the app is not valid. */
class InvalidGoogleCodeException : RuntimeException("The Google code is not valid")
