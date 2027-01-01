package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.feature.admin.AdminDirectory
import com.gbetton.ramonage.feature.contacts.ContactsConsentAtSignIn
import com.gbetton.ramonage.feature.contacts.PendingContactsConsentFilter
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order
import org.springframework.http.HttpStatus
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.access.intercept.AuthorizationFilter
import org.springframework.security.web.authentication.HttpStatusEntryPoint
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository
import org.springframework.security.web.csrf.CsrfFilter

/**
 * Administrators sign in with their Google account only (OpenID Connect), and the session is kept by a cookie, like the
 * one of a customer, who signs in with a route of the API, or with Google through filters of their own.
 * The API answers 401 instead of redirecting: the front end shows its own sign-in screen.
 */
@Configuration
class SecurityConfig(
    private val registrations: ClientRegistrationRepository,
    private val publicSite: PublicSite,
    private val customerAccounts: CustomerAccounts,
    private val customerAccountHolders: CustomerAccountHolders,
    repeatedAttempts: RepeatedAttempts,
) {
    /** A single one, as a customer who signs in with Google or with a password is counted together. */
    private val clientLimits = ClientLimitFilter(repeatedAttempts)

    /**
     * The two addresses of the sign-in of a customer with Google, and nothing else. The Google account that Spring
     * Security signs in is what an administrator is in the session: here it lasts for the request only, and
     * [CustomerGoogleSignIn] opens the session of the customer in its place.
     */
    @Bean
    @Order(1)
    fun customerGoogleSignInFilterChain(
        http: HttpSecurity,
        googleCustomers: GoogleCustomers,
    ): SecurityFilterChain {
        val signIn = CustomerGoogleSignIn(googleCustomers)
        return http
            .securityMatcher(CustomerGoogleSignIn.START_PATH, CustomerGoogleSignIn.RETURN_PATH)
            .securityContext { it.securityContextRepository(RequestAttributeSecurityContextRepository()) }
            .authorizeHttpRequests { it.anyRequest().denyAll() }
            .oauth2Login {
                it
                    .loginPage(CustomerGoogleSignIn.SIGN_IN_PAGE)
                    .authorizationEndpoint { endpoint -> endpoint.authorizationRequestResolver(accountChooser()) }
                    // Said here, else Spring Security takes the bean of the administrators.
                    .userInfoEndpoint { userInfo -> userInfo.oidcUserService(OidcUserService()) }
                    .successHandler(signIn)
                    .failureHandler(signIn)
            }.requestCache { it.disable() }
            .csrf { it.spa().csrfTokenRepository(SessionCsrfTokenRepository()) }
            .addFilterAfter(CsrfCookieFilter(), CsrfFilter::class.java)
            .addFilterAfter(ClosedCustomerGoogleSignInFilter(customerAccounts), CsrfFilter::class.java)
            .addFilterAfter(clientLimits, CsrfFilter::class.java)
            // Last, so that a refused request opens no session.
            .addFilterAfter(AppointmentPurposeFilter(), CsrfFilter::class.java)
            .build()
    }

    @Bean
    fun securityFilterChain(
        http: HttpSecurity,
        adminOidcUserService: AdminOidcUserService,
        signInFailureHandler: SignInFailureHandler,
        contactsConsentAtSignIn: ContactsConsentAtSignIn,
        admins: AdminDirectory,
    ): SecurityFilterChain =
        http
            .authorizeHttpRequests { RouteAccess.apply(it, publicSite, customerAccounts) }
            .oauth2Login {
                it
                    .loginPage(SignInFailureHandler.SIGN_IN_PAGE)
                    .authorizationEndpoint { endpoint ->
                        endpoint.authorizationRequestResolver(accountChooser())
                    }.userInfoEndpoint { userInfo -> userInfo.oidcUserService(adminOidcUserService) }
                    .successHandler(contactsConsentAtSignIn)
                    .failureHandler(signInFailureHandler)
            }.exceptionHandling { it.authenticationEntryPoint(HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)) }
            // Nothing comes back to a refused request after the sign-in. Kept, it would open a session without a CSRF
            // token, for which the next requests, sent together, would each make their own.
            .requestCache { it.disable() }
            .logout {
                it
                    .logoutUrl("/api/logout")
                    .logoutSuccessHandler(HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT))
            }
            // The front end reads the XSRF-TOKEN cookie and sends it back in the X-XSRF-TOKEN header; the back end
            // checks it against the copy kept in the session.
            .csrf {
                // The tasks come from Cloud Tasks, not from a browser: no session, no cookie, an ID token instead.
                // The callback form of the visitors relies on no session either, so nobody can misuse one through it.
                it
                    .spa()
                    .csrfTokenRepository(SessionCsrfTokenRepository())
                    .ignoringRequestMatchers("/tasks/**", "/api/callback")
            }.addFilterAfter(CsrfCookieFilter(), CsrfFilter::class.java)
            // Once the CSRF token is checked, and before the code of a sign-in is sent to Google.
            .addFilterAfter(clientLimits, CsrfFilter::class.java)
            // An administrator removed by another is signed out at the next request, before any page or data.
            .addFilterBefore(RemovedAdminFilter(admins), AuthorizationFilter::class.java)
            // So is a customer once the customer accounts are closed.
            .addFilterBefore(ClosedCustomerAccountsFilter(customerAccounts), AuthorizationFilter::class.java)
            // And one whose own account is gone.
            .addFilterBefore(RemovedCustomerFilter(customerAccountHolders), AuthorizationFilter::class.java)
            // The configured account that left its contacts consent is signed out too, before any page or data.
            .addFilterBefore(PendingContactsConsentFilter(), AuthorizationFilter::class.java)
            .build()

    /**
     * Has Google ask which account signs in every time, rather than take the one signed in to the browser without
     * a word: another administrator's account, or another member of the family's, could then sign in in place of the
     * intended one.
     */
    private fun accountChooser() =
        DefaultOAuth2AuthorizationRequestResolver(
            registrations,
            OAuth2AuthorizationRequestRedirectFilter.DEFAULT_AUTHORIZATION_REQUEST_BASE_URI,
        ).apply {
            setAuthorizationRequestCustomizer { request ->
                request.additionalParameters { it["prompt"] = "select_account" }
            }
        }
}
