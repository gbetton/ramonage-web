package com.gbetton.ramonage.feature.location

import com.gbetton.ramonage.feature.address.AddressServiceException
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.background.BackgroundWorker
import com.gbetton.ramonage.feature.customer.CustomerChanged
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionalEventListener

/**
 * Locates the customers' addresses in the background, at start and after each change: saving a customer never waits
 * for the geocoding service. One address at a time; when the service does not answer, the others wait for the next
 * change or start.
 */
@Component
// Off in the tests, so that they never call the geocoding service.
@ConditionalOnProperty("ramonage.location.locate-addresses", havingValue = "true", matchIfMissing = true)
class CustomerLocator(
    private val store: CustomerLocationStore,
    private val geocoder: Geocoder,
    private val dispatcher: BackgroundDispatcher,
) : BackgroundWorker {
    override val work = BackgroundWork.ADDRESS_LOCATION

    // Once the change is committed, so that the customer is there to locate.
    @TransactionalEventListener(fallbackExecution = true)
    fun on(change: CustomerChanged) {
        if (change.change != CustomerChanged.Change.DELETED) {
            dispatcher.dispatch(work)
        }
    }

    @EventListener(ApplicationReadyEvent::class)
    fun onStart() {
        dispatcher.dispatch(work)
    }

    /** Locates every address not located yet, a batch at a time. */
    override fun run() {
        try {
            do {
                val batch = store.findToLocate(BATCH_SIZE)
                batch.forEach { store.save(it.customerId, it.address, geocoder.locate(it.address)) }
            } while (batch.isNotEmpty())
        } catch (error: AddressServiceException) {
            // Only the kind of failure: the message of the cause holds the URL, and so a customer's address.
            log.warn("Addresses not located: {}", error.cause?.javaClass?.simpleName)
        }
    }

    private companion object {
        const val BATCH_SIZE = 50
        val log = LoggerFactory.getLogger(CustomerLocator::class.java)
    }
}
