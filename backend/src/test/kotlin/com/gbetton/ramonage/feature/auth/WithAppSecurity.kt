package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.feature.admin.AdminDirectory
import com.gbetton.ramonage.feature.admin.AdminStore
import com.gbetton.ramonage.feature.admin.InMemoryAdminStore
import com.gbetton.ramonage.feature.contacts.ContactsConsentAtSignIn
import com.gbetton.ramonage.feature.contacts.GoogleContactsProperties
import com.gbetton.ramonage.feature.contacts.InMemoryGoogleAccountStore
import com.gbetton.ramonage.feature.instance.InstanceProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.test.context.TestPropertySource
import java.util.UUID

/**
 * Applies the security rules of the app to a `@WebMvcTest`, which does not load them on its own. The primary
 * administrator is admin@example.com, and the administrators added in the app are kept in memory: see
 * [InMemoryAdminStore]. The public site and the customer accounts are open, unless a test closes them: see
 * [SwitchedPublicSite] and [SwitchedCustomerAccounts]. Every customer has an account: see
 * [SwitchedCustomerAccountHolders]. No customer signs in with Google: see [NoGoogleCustomers]. After a sign-in, the
 * contacts of ramonage@example.com are never connected.
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS)
@Import(
    SecurityConfig::class,
    AdminOidcUserService::class,
    AdminDirectory::class,
    SignInFailureHandler::class,
    InMemoryAdminStoreConfig::class,
    SwitchedPublicSite::class,
    SwitchedCustomerAccounts::class,
    SwitchedCustomerAccountHolders::class,
    NoGoogleCustomers::class,
    RepeatedAttempts::class,
    SignInSuccessConfig::class,
)
@EnableConfigurationProperties(InstanceProperties::class)
@TestPropertySource(properties = ["ramonage.instance.default-admin-email=admin@example.com"])
annotation class WithAppSecurity

@TestConfiguration
class InMemoryAdminStoreConfig {
    @Bean
    fun adminStore(): AdminStore = InMemoryAdminStore()
}

/** Something open to the visitors that a test closes. */
abstract class SwitchedOpening {
    protected var open = true
        private set

    /** Closes it during [test] only, as the tests share it. */
    fun whileClosed(test: () -> Unit) {
        open = false
        try {
            test()
        } finally {
            open = true
        }
    }
}

class SwitchedPublicSite :
    SwitchedOpening(),
    PublicSite {
    override fun isOpen() = open
}

class SwitchedCustomerAccounts :
    SwitchedOpening(),
    CustomerAccounts {
    override fun areOpen() = open
}

/** Every customer has an account, but during `whileClosed`. */
class SwitchedCustomerAccountHolders :
    SwitchedOpening(),
    CustomerAccountHolders {
    override fun hasAccount(customerId: UUID) = open
}

/** No record has the address of a Google account. */
class NoGoogleCustomers : GoogleCustomers {
    override fun signIn(email: String): UUID? = null
}

@TestConfiguration
class SignInSuccessConfig {
    @Bean
    fun contactsConsentAtSignIn() =
        ContactsConsentAtSignIn(
            InMemoryGoogleAccountStore(),
            GoogleContactsProperties(account = "ramonage@example.com", tokenKey = "00".repeat(32)),
        )
}
