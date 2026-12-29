package com.gbetton.ramonage.feature.customeraccount

import com.gbetton.ramonage.api.CustomerSignInApi
import com.gbetton.ramonage.api.model.CustomerCredentials
import com.gbetton.ramonage.api.model.CustomerLinkRequest
import com.gbetton.ramonage.api.model.CustomerPasswordChoice
import com.gbetton.ramonage.common.EmailAddress
import com.gbetton.ramonage.feature.auth.ClientAttempts
import com.gbetton.ramonage.feature.auth.CustomerSessions
import com.gbetton.ramonage.feature.auth.SignedInCustomer
import com.gbetton.ramonage.feature.auth.openSession
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Duration

/** For everyone while the customer accounts are open, checked by RouteAccess. */
@RestController
@RequestMapping("/api")
class CustomerSignInController(
    private val requests: CustomerLinkRequests,
    private val passwords: CustomerPasswords,
    private val signIn: CustomerSignIn,
    private val sessions: CustomerSessions,
) : CustomerSignInApi {
    // Counted whether the address is a customer's or not, so that the limits do not tell either.
    private val linkRequests = ClientAttempts(MAX_LINKS, PERIOD)
    private val signIns = ClientAttempts(MAX_SIGN_INS, PERIOD)

    override fun signInCustomer(customerCredentials: CustomerCredentials): ResponseEntity<Unit> {
        val email = EmailAddress.normalize(customerCredentials.email)
        // What is not an address has no account to protect, and could be a long text to keep in memory.
        if (EmailAddress.isValid(email) && !signIns.allow(email)) {
            log.warn("Refused the sign-in of a customer: too many attempts for the same address")
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build()
        }
        return ResponseEntity.status(signIn(email, customerCredentials.password)).build()
    }

    private fun signIn(
        email: String,
        password: String,
    ): HttpStatus {
        val customerId = signIn.check(email, password)
        if (customerId == null) {
            log.warn("Refused the sign-in of a customer: wrong address or password")
            return HttpStatus.UNAUTHORIZED
        }
        openSession(
            UsernamePasswordAuthenticationToken.authenticated(SignedInCustomer(customerId), null, emptyList()),
        )
        return HttpStatus.NO_CONTENT
    }

    override fun requestCustomerLink(customerLinkRequest: CustomerLinkRequest): ResponseEntity<Unit> {
        val email = EmailAddress.normalize(customerLinkRequest.email)
        val status =
            when {
                !EmailAddress.isValid(email) -> {
                    HttpStatus.BAD_REQUEST
                }

                !linkRequests.allow(email) -> {
                    log.warn("Refused a link for a customer: too many asked for the same address")
                    HttpStatus.TOO_MANY_REQUESTS
                }

                else -> {
                    requests.add(email, forgotten = customerLinkRequest.forgotten == true)
                    HttpStatus.NO_CONTENT
                }
            }
        return ResponseEntity.status(status).build()
    }

    override fun chooseCustomerPassword(customerPasswordChoice: CustomerPasswordChoice): ResponseEntity<Unit> {
        val outcome = passwords.choose(LinkToken(customerPasswordChoice.token), customerPasswordChoice.password)
        val status =
            when (outcome) {
                is CustomerPasswords.Outcome.Saved -> {
                    // Whoever has the link is the customer: the attempts made before do not keep them out.
                    signIns.forget(outcome.owner.email)
                    // Once the password is changed, so that the previous one opens no session after that; Spring
                    // Session has a transaction of its own anyway. When it fails, the customer is told so. Trying
                    // again says that the link was used, and leads to a new one, which closes the sessions.
                    sessions.close(outcome.owner.customerId)
                    HttpStatus.NO_CONTENT
                }

                CustomerPasswords.Outcome.InvalidPassword -> {
                    HttpStatus.BAD_REQUEST
                }

                CustomerPasswords.Outcome.InvalidLink -> {
                    HttpStatus.GONE
                }
            }
        return ResponseEntity.status(status).build()
    }

    internal companion object {
        /** Enough to ask again when an email is late; keeps somebody else from filling a mailbox. */
        const val MAX_LINKS = 3

        /** Enough to look for a forgotten password; the number that the CNIL gives as an example. */
        const val MAX_SIGN_INS = 10

        /** The front end tells to wait this long. */
        private val PERIOD = Duration.ofHours(1)
        private val log = LoggerFactory.getLogger(CustomerSignInController::class.java)
    }
}
