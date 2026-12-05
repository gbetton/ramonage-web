package com.gbetton.ramonage.feature.location

import com.gbetton.ramonage.feature.address.AddressServiceException
import com.gbetton.ramonage.feature.customer.CustomerChanged
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.gbetton.ramonage.feature.customer.camilleFields
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class CustomerLocatorTest {
    private val store = mockk<CustomerLocationStore>()
    private val geocoder = mockk<Geocoder>()
    private val executor = Executors.newSingleThreadExecutor()
    private val locator = CustomerLocator(store, geocoder, executor)

    private val camille = AddressToLocate(UUID.randomUUID(), "12 Rue des Lilas 74000 Annecy")
    private val paul = AddressToLocate(UUID.randomUUID(), "3 Chemin du Lac 74600 Seynod")
    private val annecy = Coordinates(45.9, 6.12)

    private fun change(kind: CustomerChanged.Change) =
        CustomerChanged(StoredCustomer(camille.customerId, camilleFields, Instant.now(), Instant.now()), kind, "a@b.fr")

    private fun finish() {
        executor.shutdown()
        assertTrue(executor.awaitTermination(1, TimeUnit.SECONDS))
    }

    @Test
    fun `locates every address left at start, a batch at a time, keeping those not found too`() {
        every { store.findToLocate(50) } returnsMany listOf(listOf(camille), listOf(paul), emptyList())
        every { geocoder.locate(camille.address) } returns annecy
        every { geocoder.locate(paul.address) } returns null
        justRun { store.save(any(), any(), any()) }

        locator.onStart()
        finish()

        verify {
            store.save(camille.customerId, camille.address, annecy)
            store.save(paul.customerId, paul.address, null)
        }
    }

    @Test
    fun `locates after a customer is created or changed, not deleted`() {
        every { store.findToLocate(50) } returns emptyList()

        locator.on(change(CustomerChanged.Change.CREATED))
        locator.on(change(CustomerChanged.Change.UPDATED))
        locator.on(change(CustomerChanged.Change.DELETED))
        finish()

        verify(exactly = 2) { store.findToLocate(50) }
    }

    @Test
    fun `stops when the service does not answer, and locates again at the next change`() {
        every { store.findToLocate(50) } returnsMany listOf(listOf(camille, paul), listOf(camille, paul), emptyList())
        every { geocoder.locate(camille.address) } throws
            AddressServiceException(IllegalStateException("down")) andThen annecy
        every { geocoder.locate(paul.address) } returns annecy
        justRun { store.save(any(), any(), any()) }

        locator.onStart()
        locator.on(change(CustomerChanged.Change.UPDATED))
        finish()

        verify(exactly = 1) { store.save(camille.customerId, camille.address, annecy) }
        verify(exactly = 1) { store.save(paul.customerId, paul.address, annecy) }
    }

    @Test
    fun `keeps locating after another failure`() {
        every { store.findToLocate(50) } throws IllegalStateException("database down") andThen emptyList()

        locator.onStart()
        locator.onStart()
        finish()

        verify(exactly = 2) { store.findToLocate(50) }
    }
}
