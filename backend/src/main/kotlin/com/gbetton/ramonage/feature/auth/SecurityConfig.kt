package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.feature.admin.AdminDirectory
import com.gbetton.ramonage.feature.contacts.ContactsConsentAtSignIn
import com.gbetton.ramonage.feature.contacts.PendingContactsConsentFilter
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpStatus
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.access.intercept.AuthorizationFilter
import org.springframework.security.web.authentication.HttpStatusEntryPoint
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler
import org.springframework.security.web.csrf.CsrfFilter

/**
 * Administrators sign in with their Google account only (OpenID Connect), and the session is kept by a cookie.
 * The API answers 401 instead of redirecting: the front end shows its own sign-in screen.
 */
@Configuration
class SecurityConfig(
    private val registrations: ClientRegistrationRepository,
    private val googleSignInAttempts: GoogleSignInAttempts,
) {
    @Bean
    fun securityFilterChain(
        http: HttpSecurity,
        adminOidcUserService: AdminOidcUserService,
        signInFailureHandler: SignInFailureHandler,
        contactsConsentAtSignIn: ContactsConsentAtSignIn,
        admins: AdminDirectory,
    ): SecurityFilterChain =
        http
            .authorizeHttpRequests {
                // Before anyone signs in: the state of the server, the instance (which the Android app calls
                // first, for its CSRF token), and the sign-in of the Android app with a Google ID token or a one-time
                // code, checked by its controller.
                it
                    .requestMatchers(
                        "/api/status",
                        "/api/instance",
                        "/api/sign-in/google",
                        "/api/sign-in/google/code",
                        "/actuator/health",
                        "/error",
                    ).permitAll()
                    // The tasks of the Cloud Tasks queue, checked by their controller with their ID token.
                    .requestMatchers("/tasks/**")
                    .permitAll()
                    .anyRequest()
                    .authenticated()
            }.oauth2Login {
                it
                    .loginPage(SignInFailureHandler.SIGN_IN_PAGE)
                    .authorizationEndpoint { endpoint ->
                        endpoint.authorizationRequestResolver(accountChooser())
                    }.userInfoEndpoint { userInfo -> userInfo.oidcUserService(adminOidcUserService) }
                    .successHandler(contactsConsentAtSignIn)
                    .failureHandler(signInFailureHandler)
            }.exceptionHandling { it.authenticationEntryPoint(HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)) }
            .logout {
                it
                    .logoutUrl("/api/logout")
                    .logoutSuccessHandler(HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT))
            }
            // The front end reads the XSRF-TOKEN cookie and sends it back in the X-XSRF-TOKEN header; the back end
            // checks it against the copy kept in the session.
            .csrf {
                // The tasks come from Cloud Tasks, not from a browser: no session, no cookie, an ID token instead.
                it.spa().csrfTokenRepository(SessionCsrfTokenRepository()).ignoringRequestMatchers("/tasks/**")
            }.addFilterAfter(CsrfCookieFilter(), CsrfFilter::class.java)
            // Once the CSRF token is checked, and before the code of a sign-in is sent to Google.
            .addFilterAfter(GoogleSignInLimitFilter(googleSignInAttempts), CsrfFilter::class.java)
            // An administrator removed by another is signed out at the next request, before any page or data.
            .addFilterBefore(RemovedAdminFilter(admins), AuthorizationFilter::class.java)
            // The configured account that left its contacts consent is signed out too, before any page or data.
            .addFilterBefore(PendingContactsConsentFilter(), AuthorizationFilter::class.java)
            .build()

    /**
     * Has Google ask which account signs in every time, rather than take the one signed in to the browser without
     * a word: another administrator's account could then sign in in place of the intended one.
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
