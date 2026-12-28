package com.gbetton.ramonage.feature.customeraccount

import com.gbetton.ramonage.api.CustomerSignInApi
import com.gbetton.ramonage.api.model.CustomerCredentials
import com.gbetton.ramonage.api.model.CustomerLinkRequest
import com.gbetton.ramonage.api.model.CustomerPasswordChoice
import com.gbetton.ramonage.common.EmailAddress
import com.gbetton.ramonage.feature.auth.ClientAttempts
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
) : CustomerSignInApi {
    /** Counted whether the address is a customer's or not, so that the limit does not tell either. */
    private val attempts = ClientAttempts(MAX_LINKS, PERIOD)

    override fun signInCustomer(customerCredentials: CustomerCredentials): ResponseEntity<Unit> {
        val customerId = signIn.check(customerCredentials.email, customerCredentials.password)
        if (customerId == null) {
            log.warn("Refused the sign-in of a customer: wrong address or password")
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        }
        openSession(
            UsernamePasswordAuthenticationToken.authenticated(SignedInCustomer(customerId), null, emptyList()),
        )
        return ResponseEntity.noContent().build()
    }

    override fun requestCustomerLink(customerLinkRequest: CustomerLinkRequest): ResponseEntity<Unit> {
        val email = EmailAddress.normalize(customerLinkRequest.email)
        val status =
            when {
                !EmailAddress.isValid(email) -> {
                    HttpStatus.BAD_REQUEST
                }

                !attempts.allow(email) -> {
                    log.warn("Refused a link for a customer: too many asked for the same address")
                    HttpStatus.TOO_MANY_REQUESTS
                }

                else -> {
                    requests.add(email)
                    HttpStatus.NO_CONTENT
                }
            }
        return ResponseEntity.status(status).build()
    }

    override fun chooseCustomerPassword(customerPasswordChoice: CustomerPasswordChoice): ResponseEntity<Unit> {
        val outcome = passwords.choose(LinkToken(customerPasswordChoice.token), customerPasswordChoice.password)
        val status =
            when (outcome) {
                CustomerPasswords.Outcome.SAVED -> HttpStatus.NO_CONTENT
                CustomerPasswords.Outcome.INVALID_PASSWORD -> HttpStatus.BAD_REQUEST
                CustomerPasswords.Outcome.INVALID_LINK -> HttpStatus.GONE
            }
        return ResponseEntity.status(status).build()
    }

    internal companion object {
        /** Enough to ask again when an email is late; keeps somebody else from filling a mailbox. */
        const val MAX_LINKS = 3

        /** The front end tells to wait this long. */
        private val PERIOD = Duration.ofHours(1)
        private val log = LoggerFactory.getLogger(CustomerSignInController::class.java)
    }
}
