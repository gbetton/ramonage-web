package com.gbetton.ramonage.feature.location

import com.gbetton.ramonage.feature.address.AddressServiceException
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.customer.CustomerChanged
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.gbetton.ramonage.feature.customer.camilleFields
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Instant
import java.util.UUID

class CustomerLocatorTest {
    private val store = mockk<CustomerLocationStore>()
    private val geocoder = mockk<Geocoder>()
    private val dispatched = mutableListOf<BackgroundWork>()
    private val locator = CustomerLocator(store, geocoder) { dispatched += it }

    private val camille = AddressToLocate(UUID.randomUUID(), "12 Rue des Lilas 74000 Annecy")
    private val paul = AddressToLocate(UUID.randomUUID(), "3 Chemin du Lac 74600 Seynod")
    private val annecy = Coordinates(45.9, 6.12)

    private fun change(kind: CustomerChanged.Change) =
        CustomerChanged(StoredCustomer(camille.customerId, camilleFields, Instant.now(), Instant.now()), kind, "a@b.fr")

    @Test
    fun `asks to locate at start, and after a customer is created or changed, not deleted`() {
        locator.onStart()
        locator.on(change(CustomerChanged.Change.CREATED))
        locator.on(change(CustomerChanged.Change.UPDATED))
        locator.on(change(CustomerChanged.Change.DELETED))

        assertEquals(List(3) { BackgroundWork.ADDRESS_LOCATION }, dispatched)
    }

    @Test
    fun `locates every address left, a batch at a time, keeping those not found too`() {
        every { store.findToLocate(50) } returnsMany listOf(listOf(camille), listOf(paul), emptyList())
        every { geocoder.locate(camille.address) } returns annecy
        every { geocoder.locate(paul.address) } returns null
        justRun { store.save(any(), any(), any()) }

        locator.run()

        verify {
            store.save(camille.customerId, camille.address, annecy)
            store.save(paul.customerId, paul.address, null)
        }
    }

    @Test
    fun `stops when the service does not answer, and locates the others at the next run`() {
        every { store.findToLocate(50) } returnsMany listOf(listOf(camille, paul), listOf(camille, paul), emptyList())
        every { geocoder.locate(camille.address) } throws
            AddressServiceException(IllegalStateException("down")) andThen annecy
        every { geocoder.locate(paul.address) } returns annecy
        justRun { store.save(any(), any(), any()) }

        locator.run()
        locator.run()

        verify(exactly = 1) { store.save(camille.customerId, camille.address, annecy) }
        verify(exactly = 1) { store.save(paul.customerId, paul.address, annecy) }
    }

    @Test
    fun `fails on another failure, to be run again`() {
        every { store.findToLocate(50) } throws IllegalStateException("database down")

        assertThrows<IllegalStateException> { locator.run() }
    }
}
