package com.gbetton.ramonage.feature.phone

import com.gbetton.ramonage.feature.admin.AdminRemoved
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/** Has the phones of an administrator go with their access. */
@Component
class RemovedAdminPhones(
    private val phones: PhoneStore,
) {
    // In the transaction of the removal: an administrator added again later starts without a phone.
    @EventListener
    fun follow(event: AdminRemoved) = phones.removeAllOf(event.email)
}
