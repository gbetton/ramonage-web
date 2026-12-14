package com.gbetton.ramonage.feature.location

import com.gbetton.ramonage.feature.address.AddressServiceException
import com.gbetton.ramonage.feature.customer.CustomerChanged
import jakarta.annotation.PreDestroy
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionalEventListener
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Locates the customers' addresses in the background, at start and after each change: saving a customer never waits
 * for the geocoding service. One address at a time; when the service does not answer, the others wait for the next
 * change or start.
 */
@Component
// Off in the tests, so that they never call the geocoding service.
@ConditionalOnProperty("ramonage.location.locate-addresses", havingValue = "true", matchIfMissing = true)
class CustomerLocator internal constructor(
    private val store: CustomerLocationStore,
    private val geocoder: Geocoder,
    private val executor: ExecutorService,
) {
    @Autowired
    constructor(store: CustomerLocationStore, geocoder: Geocoder) : this(
        store,
        geocoder,
        Executors.newSingleThreadExecutor(Thread.ofPlatform().name("customer-locator").factory()),
    )

    // Once the change is committed, so that the customer is there to locate.
    @TransactionalEventListener(fallbackExecution = true)
    fun on(change: CustomerChanged) {
        if (change.change != CustomerChanged.Change.DELETED) {
            queue()
        }
    }

    @EventListener(ApplicationReadyEvent::class)
    fun onStart() {
        queue()
    }

    private fun queue() {
        executor.execute {
            try {
                locateAll()
            } catch (error: AddressServiceException) {
                // Only the kind of failure: the message of the cause holds the URL, and so a customer's address.
                log.warn("Addresses not located: {}", error.cause?.javaClass?.simpleName)
            } catch (
                // Anything else, such as the database being down: logged, and the next changes still locate.
                @Suppress("TooGenericExceptionCaught") error: Exception,
            ) {
                log.error("Addresses not located", error)
            }
        }
    }

    /** Locates every address not located yet, a batch at a time. */
    internal fun locateAll() {
        do {
            val batch = store.findToLocate(BATCH_SIZE)
            batch.forEach { store.save(it.customerId, it.address, geocoder.locate(it.address)) }
        } while (batch.isNotEmpty())
    }

    /** Stops locating when the back end stops: the addresses left are located at the next start. */
    @PreDestroy
    fun stop() {
        executor.shutdownNow()
        executor.awaitTermination(STOP_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    }

    private companion object {
        const val BATCH_SIZE = 50
        const val STOP_TIMEOUT_SECONDS = 10L
        val log = LoggerFactory.getLogger(CustomerLocator::class.java)
    }
}
