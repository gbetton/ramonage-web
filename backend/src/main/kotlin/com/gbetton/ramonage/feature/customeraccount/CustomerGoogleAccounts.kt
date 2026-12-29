package com.gbetton.ramonage.feature.customeraccount

import com.gbetton.ramonage.common.EmailAddress
import com.gbetton.ramonage.feature.auth.GoogleCustomers
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** Finds the customer of a Google account by the address of their record, as for a link sent by email. */
@Component
class CustomerGoogleAccounts(
    private val accounts: CustomerAccountStore,
) : GoogleCustomers {
    @Transactional
    override fun signIn(email: String): UUID? = accounts.signInWithoutPassword(EmailAddress.normalize(email))
}
