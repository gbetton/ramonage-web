package com.gbetton.ramonage.feature.customer

import org.springframework.stereotype.Component
import java.util.UUID

/** Refuses the details of a customer that are valid, but not possible with what is already stored. */
@Component
class CustomerConflicts(
    private val store: CustomerStore,
) {
    /** The [phone] must be of no customer other than [except]; it must be locked, so that it stays free. */
    fun checkPhone(
        phone: String,
        except: UUID?,
    ) {
        val holder = store.findByPhone(phone)
        if (holder != null && holder.id != except) throw CustomerPhoneUsedException(holder)
    }

    /** The [email], if any, must be of no customer other than [except]; it must be locked, so that it stays free. */
    fun checkEmail(
        email: String?,
        except: UUID?,
    ) {
        if (email != null && store.findByEmail(email).any { it.id != except }) throw CustomerEmailUsedException()
    }
}

/** The [holder] has the phone number; neither is in the message, which may be logged. */
class CustomerPhoneUsedException(
    val holder: StoredCustomer,
) : RuntimeException("The phone number is already the one of another customer")

/** Without the address: the message may be logged. */
class CustomerEmailUsedException : RuntimeException("The e-mail address is already the one of another customer")
