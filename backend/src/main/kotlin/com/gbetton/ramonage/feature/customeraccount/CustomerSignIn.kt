package com.gbetton.ramonage.feature.customeraccount

import com.gbetton.ramonage.common.EmailAddress
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import java.util.UUID

/** Checks the email address and the password that a customer signs in with. */
@Component
class CustomerSignIn(
    private val accounts: CustomerAccountStore,
    private val encoder: PasswordEncoder,
) {
    /** Checked for an address without an account, so that the answer takes as long as for a wrong password. */
    private val nobodysHash = checkNotNull(encoder.encode(UUID.randomUUID().toString()))

    /** The customer who signs in, or null when the address or the password is wrong, without telling which. */
    fun check(
        email: String,
        password: String,
    ): UUID? {
        val account = accounts.find(EmailAddress.normalize(email))
        val matches = encoder.matches(CustomerPasswords.normalize(password), account?.passwordHash ?: nobodysHash)
        return account?.customerId?.takeIf { matches }?.also { accounts.recordSignIn(it) }
    }
}
