package com.gbetton.ramonage.feature.contacts

import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin

/** The sign-in of the primary administrator of the tests: see WithAppSecurity and the application.yaml of the tests. */
val primaryAdmin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

/** The consent for the contacts, as sent to Google. */
val contactsAuthorization: OAuth2AuthorizationRequest =
    OAuth2AuthorizationRequest
        .authorizationCode()
        .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
        .clientId("test-client-id")
        .redirectUri("http://localhost/oauth2/google-contacts/callback")
        .state("state-1")
        .build()
