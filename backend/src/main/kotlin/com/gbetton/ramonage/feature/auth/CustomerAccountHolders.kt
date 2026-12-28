package com.gbetton.ramonage.feature.auth

import java.util.UUID

/** Which customers have an account: the session of one who has none any more ends (see [RemovedCustomerFilter]). */
fun interface CustomerAccountHolders {
    fun hasAccount(customerId: UUID): Boolean
}
