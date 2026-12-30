package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.feature.opening.SiteOpening
import com.gbetton.ramonage.feature.opening.SiteOpeningMemory
import com.gbetton.ramonage.feature.opening.SiteOpeningStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.security.authentication.AnonymousAuthenticationToken
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.security.core.authority.AuthorityUtils
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken
import org.springframework.security.oauth2.core.oidc.OidcIdToken
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser
import org.springframework.security.web.access.WebInvocationPrivilegeEvaluator
import org.springframework.web.method.HandlerMethod
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Instant
import java.util.UUID

/**
 * Who can call each route, on the real list of routes of the whole app. The rules are asked directly: over HTTP, a
 * missing CSRF token would answer 403 too. Skipped on machines without Docker; CI always runs it.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class RouteAccessTest(
    @Autowired private val access: WebInvocationPrivilegeEvaluator,
    @Autowired private val opening: SiteOpeningStore,
    @Autowired private val openingMemory: SiteOpeningMemory,
    @Autowired @Qualifier("requestMappingHandlerMapping") private val mapping: RequestMappingHandlerMapping,
) {
    private data class Route(
        val method: String,
        val pattern: String,
    )

    private val visitor: Authentication =
        AnonymousAuthenticationToken("key", "visitor", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"))
    private val customer: Authentication =
        UsernamePasswordAuthenticationToken.authenticated(SignedInCustomer(UUID.randomUUID()), null, emptyList())
    private val admin: Authentication =
        Instant.now().let { now ->
            val claims = mapOf<String, Any>("sub" to "123", "email" to "admin@example.com")
            val user = DefaultOidcUser(emptyList(), OidcIdToken("token", now, now.plusSeconds(3600), claims))
            OAuth2AuthenticationToken(user, user.authorities, "google")
        }

    private val routes: Map<Route, HandlerMethod> =
        mapping.handlerMethods
            .flatMap { (info, handler) ->
                val methods =
                    info.methodsCondition.methods
                        .map { it.name }
                        .ifEmpty { listOf("GET") }
                info.patternValues.flatMap { pattern -> methods.map { Route(it, pattern) to handler } }
            }.toMap()

    private fun Authentication.canCall(route: Route) =
        access.isAllowed("", route.pattern.replace(Regex("\\{[^}]+}"), "1"), route.method, this)

    private fun open(
        publicSite: Boolean,
        customerAccount: Boolean,
    ) {
        opening.save(SiteOpening(publicSite, customerAccount), by = "admin@example.com")
        openingMemory.forget()
    }

    private fun openToVisitors() =
        routes.keys
            .filter { visitor.canCall(it) }
            .map { it.pattern }
            .toSet()

    @BeforeEach
    fun openAll() = open(publicSite = true, customerAccount = true)

    @Test
    fun `says who can call every route`() {
        val undeclared = routes.keys.filter { !admin.canCall(it) && !customer.canCall(it) && !visitor.canCall(it) }

        assertTrue(routes.size > 30, "The routes of the app are not found: $routes")
        assertEquals(emptyList<Route>(), undeclared, "Add these routes to RouteAccess, for those who can call them")
    }

    @Test
    fun `opens to visitors only the routes needed before signing in`() {
        assertEquals(
            setOf(
                "/api/status",
                "/api/instance",
                "/api/session",
                "/api/company",
                "/api/callback",
                "/api/towns",
                "/api/customer-sign-in",
                "/api/customer-sign-in/link",
                "/api/customer-sign-in/password",
                "/api/sign-in/google",
                "/api/sign-in/google/code",
                "/tasks/{work}",
                "/tasks/backup-access",
                "/error",
            ),
            openToVisitors(),
        )
    }

    @Test
    fun `refuses the routes of the public site to everyone while it is closed, and only those`() {
        val whileOpen = openToVisitors()
        open(publicSite = false, customerAccount = true)

        val publicSite = setOf("/api/company", "/api/callback", "/api/towns")
        assertEquals(whileOpen - publicSite - CUSTOMER_SIGN_IN, openToVisitors())
        val reached = routes.keys.filter { it.pattern in publicSite && (admin.canCall(it) || customer.canCall(it)) }
        assertEquals(emptyList<Route>(), reached)
    }

    @ParameterizedTest
    @CsvSource("true, true, true", "true, false, false", "false, true, false", "false, false, false")
    fun `opens the customers' routes only while the public site and the customer account are open`(
        publicSite: Boolean,
        customerAccount: Boolean,
        expected: Boolean,
    ) {
        open(publicSite, customerAccount)

        val signIn =
            listOf("", "/link", "/password").map { Route("POST", "/api/customer-sign-in$it") }
        signIn.forEach { route ->
            listOf(visitor, customer, admin).forEach { assertEquals(expected, it.canCall(route), route.pattern) }
        }
        val space = Route("GET", "${RouteAccess.CUSTOMER_SPACE}anything")
        assertEquals(expected, customer.canCall(space))
        assertTrue(!visitor.canCall(space) && !admin.canCall(space))
    }

    @Test
    fun `leaves the public site open while the customer account is closed`() {
        val whileOpen = openToVisitors()
        open(publicSite = true, customerAccount = false)

        assertEquals(whileOpen - CUSTOMER_SIGN_IN, openToVisitors())
    }

    @Test
    fun `keeps customers out of every route but the public ones and theirs`() {
        val reached =
            routes.keys.filter {
                customer.canCall(it) && !visitor.canCall(it) && !it.pattern.startsWith(RouteAccess.CUSTOMER_SPACE)
            }

        assertEquals(emptyList<Route>(), reached)
    }

    @Test
    fun `keeps administrators out of the customer routes`() {
        val route = Route("GET", "${RouteAccess.CUSTOMER_SPACE}anything")

        assertTrue(customer.canCall(route))
        assertTrue(!admin.canCall(route) && !visitor.canCall(route))
    }

    @Test
    fun `refuses to everyone a route that is not declared`() {
        listOf("/api/new-route", "/api/customers/1/new-route").map { Route("GET", it) }.forEach { route ->
            assertTrue(listOf(admin, customer, visitor).none { it.canCall(route) }, route.pattern)
        }
    }

    @Test
    fun `never takes the customer from the request of a customer route`() {
        val naming =
            routes
                .filterKeys { it.pattern.startsWith(RouteAccess.CUSTOMER_SPACE) }
                .filter { (route, handler) -> namesCustomer(route.pattern, handler) }
                .keys

        assertEquals(emptySet<Route>(), naming, "Use signedInCustomer() instead")
    }

    @Test
    fun `notices a route that takes the customer from the request`() {
        val byPath = HandlerMethod(Samples(), "byPath", UUID::class.java)
        val byQuery = HandlerMethod(Samples(), "byQuery", UUID::class.java)
        val bySession = HandlerMethod(Samples(), "bySession", UUID::class.java)

        assertTrue(namesCustomer("/api/customer-space/{customerId}", byPath))
        assertTrue(namesCustomer("/api/customer-space/invoices", byQuery))
        assertTrue(!namesCustomer("/api/customer-space/invoices/{id}", bySession))
    }

    /** Whether a variable of the path, or a parameter or the body of the handler, tells which customer it is about. */
    private fun namesCustomer(
        pattern: String,
        handler: HandlerMethod,
    ): Boolean {
        val variables = Regex("\\{([^}:]+)").findAll(pattern).map { it.groupValues[1] }
        val parameters =
            handler.method.parameters.flatMap { p ->
                listOf(p.name) + p.type.declaredFields.map { it.name }
            }
        return (variables + parameters).any { it.equals("customerId", ignoreCase = true) }
    }

    @Suppress("unused", "UnusedParameter") // Only their signatures are read, by reflection.
    private class Samples {
        fun byPath(id: UUID) = Unit

        fun byQuery(customerId: UUID) = Unit

        fun bySession(id: UUID) = Unit
    }

    companion object {
        /** Closed with the customer account, itself closed with the public site. */
        private val CUSTOMER_SIGN_IN =
            setOf("/api/customer-sign-in", "/api/customer-sign-in/link", "/api/customer-sign-in/password")

        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
