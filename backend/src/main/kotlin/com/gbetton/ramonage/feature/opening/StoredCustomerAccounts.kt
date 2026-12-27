package com.gbetton.ramonage.feature.opening

import com.gbetton.ramonage.feature.auth.CustomerAccounts
import org.springframework.stereotype.Component

/** Asked at each request of a customer, hence kept for a few seconds: see [SiteOpeningMemory]. */
@Component
class StoredCustomerAccounts(
    private val memory: SiteOpeningMemory,
) : CustomerAccounts {
    override fun areOpen(): Boolean = memory.find().let { it.publicSite && it.customerAccount }
}
