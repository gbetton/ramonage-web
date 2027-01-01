package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.feature.appointment.AppointmentStore
import org.springframework.stereotype.Component
import java.time.Clock
import java.util.UUID

/** Refuses the details of a customer that are valid, but not possible with what is already stored. */
@Component
class CustomerConflicts(
    private val store: CustomerStore,
    private val appointments: AppointmentStore,
) {
    // Replaced by the tests, to fix the time.
    internal var clock: Clock = Clock.systemUTC()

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

    /**
     * The [address] must be the one of [previous] while the customer has an appointment planned: see
     * [checkNothingPlanned]. An appointment added meanwhile is then planned at the new address.
     */
    fun checkAddress(
        address: String,
        previous: StoredCustomer,
    ) {
        if (address == previous.fields.address) return
        checkNothingPlanned(previous.id)
    }

    /**
     * The customer must have no appointment planned, the one in progress included. They must be locked by
     * [CustomerStore.findToChange], so that an appointment added meanwhile waits.
     */
    fun checkNothingPlanned(id: UUID) {
        val planned = appointments.datesOf(id, clock.instant()).planned
        if (planned != null) throw CustomerAppointmentPlannedException(id)
    }
}

/** The [holder] has the phone number; neither is in the message, which may be logged. */
class CustomerPhoneUsedException(
    val holder: StoredCustomer,
) : RuntimeException("The phone number is already the one of another customer")

/** Without the address: the message may be logged. */
class CustomerEmailUsedException : RuntimeException("The e-mail address is already the one of another customer")

/** The address of the customer cannot change, nor can they delete their account, while an appointment is planned. */
class CustomerAppointmentPlannedException(
    id: UUID,
) : RuntimeException("The customer $id has an appointment planned")
