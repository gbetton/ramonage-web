package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.feature.admin.AdminDirectory
import com.gbetton.ramonage.feature.contacts.ContactsConsentAtSignIn
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpStatus
import org.springframework.security.config.annotation.web.builders.HttpSecurity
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
class SecurityConfig {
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
                // first, for its CSRF token), and the sign-in of the Android app with a Google ID token, checked by
                // its controller.
                it
                    .requestMatchers(
                        "/api/status",
                        "/api/instance",
                        "/api/sign-in/google",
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
                    .userInfoEndpoint { userInfo -> userInfo.oidcUserService(adminOidcUserService) }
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
            // An administrator removed by another is signed out at the next request, before any page or data.
            .addFilterBefore(RemovedAdminFilter(admins), AuthorizationFilter::class.java)
            .build()
}
