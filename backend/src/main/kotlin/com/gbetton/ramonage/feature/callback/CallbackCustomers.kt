package com.gbetton.ramonage.feature.callback

import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerInput
import com.gbetton.ramonage.feature.customer.StoredCustomer
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** Turns the visitors who asked to be called back into customers. */
@Component
class CallbackCustomers(
    private val store: CallbackRequestStore,
    private val customers: CustomerBook,
) {
    /**
     * Adds the customer of the request [id], which is then handled and linked to them, on behalf of the signed-in
     * administrator [by].
     */
    @Transactional
    fun create(
        id: UUID,
        input: CustomerInput,
        by: String,
    ): StoredCustomer {
        if (store.find(id) == null) throw UnknownCallbackRequestException(id)
        val customer = customers.create(input, by)
        // The request already has a customer, maybe since a moment ago: the one just added is rolled back.
        if (!store.setCustomer(id, customer.id)) throw CallbackCustomerExistsException(id)
        return customer
    }
}

class UnknownCallbackRequestException(
    id: UUID,
) : RuntimeException("There is no callback request $id")

class CallbackCustomerExistsException(
    id: UUID,
) : RuntimeException("The callback request $id already has a customer")
