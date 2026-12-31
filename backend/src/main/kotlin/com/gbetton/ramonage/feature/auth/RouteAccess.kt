package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.feature.contacts.GoogleContactsConnectionController
import org.springframework.security.authorization.AuthorizationDecision
import org.springframework.security.authorization.AuthorizationManager
import org.springframework.security.authorization.AuthorizationManagers.allOf
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import org.springframework.security.web.access.intercept.RequestAuthorizationContext

/**
 * Who can call each route of the back end. A route missing here is refused to everyone, and fails RouteAccessTest:
 * the routes are listed one by one, with no wildcard over the administrators' ones, so that a new one is never opened
 * without a choice. The sign-in and sign-out of Spring Security (`/oauth2/authorization`, `/login/oauth2`,
 * `/api/logout`) are not here: its filters answer them before these rules.
 */
object RouteAccess {
    /**
     * Before anyone signs in: the state of the server, the instance (which the Android app calls first, for its CSRF
     * token), who is signed in, and the sign-in of the Android app with a Google ID token or a one-time code, checked
     * by its controller.
     */
    private val PUBLIC =
        listOf(
            "/api/status",
            "/api/instance",
            "/api/session",
            "/api/sign-in/google",
            "/api/sign-in/google/code",
            "/actuator/health",
            "/error",
            // The tasks of the Cloud Tasks queue, checked by their controller with their ID token.
            "/tasks/**",
        )

    /**
     * What only serves the public site: what the home page says of the company, and its callback form with the towns it
     * suggests. Open to everyone while the public site is open, and to nobody while it is closed.
     */
    private val PUBLIC_SITE =
        listOf(
            "/api/company",
            "/api/callback",
            "/api/towns",
        )

    /**
     * The sign-in of the customers, with its links by email. Open to everyone while the customer accounts are open, and
     * to nobody while they are closed.
     */
    private val CUSTOMER_SIGN_IN =
        listOf(
            "/api/customer-sign-in",
            "/api/customer-sign-in/link",
            "/api/customer-sign-in/password",
        )

    private val ADMIN =
        listOf(
            "/api/me",
            "/api/admins",
            "/api/admins/{email}",
            "/api/phones",
            "/api/phones/removal",
            "/api/customers",
            "/api/customers/page",
            "/api/customers/{id}",
            "/api/customers/{id}/appointment-dates",
            "/api/customers/{id}/appointments",
            "/api/customers/{id}/distances",
            "/api/appointments",
            "/api/appointments/travels",
            "/api/appointments/{id}",
            "/api/appointments/{id}/calendar-sync",
            "/api/addresses",
            "/api/contact-sync",
            "/api/history",
            "/api/history/suggestions",
            "/api/callback-requests",
            "/api/callback-requests/page",
            "/api/callback-requests/{id}",
            "/api/callback-requests/{id}/customer",
            "/api/appointment-requests",
            "/api/appointment-requests/{id}/acceptance",
            "/api/appointment-requests/{id}/refusal",
            "/api/waiting-counts",
            "/api/company-settings",
            "/api/site-opening",
            "/api/working-hours",
            "/api/service-durations",
            "/api/customer-nearness",
            "/api/free-slots",
            "/api/absences",
            "/api/absences/{id}",
            "/api/planning-settings",
            "/api/route-settings",
            "/api/map-tiles/{z}/{x}/{y}",
            "/api/day-route",
            "/api/sample-data",
            "/api/sample-data/runs",
            GoogleContactsConnectionController.START_PATH,
            GoogleContactsConnectionController.CALLBACK_PATH,
        )

    /**
     * The customer routes. They never take the customer from the request, only from the session, with
     * [signedInCustomer]. Refused to everyone while the customer accounts are closed.
     */
    const val CUSTOMER_SPACE = "/api/customer-space/"

    fun apply(
        requests: AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry,
        publicSite: PublicSite,
        customerAccounts: CustomerAccounts,
    ) {
        PUBLIC.forEach { requests.requestMatchers(it).permitAll() }
        PUBLIC_SITE.forEach { requests.requestMatchers(it).access(whileOpen(publicSite::isOpen)) }
        CUSTOMER_SIGN_IN.forEach { requests.requestMatchers(it).access(whileOpen(customerAccounts::areOpen)) }
        ADMIN.forEach { requests.requestMatchers(it).access(onlyFor<OidcUser>()) }
        // Who is signed in first: a customer just signed out then gets 401, like anybody else, not 403.
        requests
            .requestMatchers("$CUSTOMER_SPACE**")
            .access(allOf(onlyFor<SignedInCustomer>(), whileOpen(customerAccounts::areOpen)))
        requests.anyRequest().denyAll()
    }

    private fun whileOpen(isOpen: () -> Boolean) =
        AuthorizationManager<RequestAuthorizationContext> { _, _ -> AuthorizationDecision(isOpen()) }

    /** The kind of a signed-in person is the type of the principal kept in the session: see [signedInAdmin]. */
    private inline fun <reified T : Any> onlyFor() =
        AuthorizationManager<RequestAuthorizationContext> { authentication, _ ->
            AuthorizationDecision(authentication.get()?.principal is T)
        }
}
