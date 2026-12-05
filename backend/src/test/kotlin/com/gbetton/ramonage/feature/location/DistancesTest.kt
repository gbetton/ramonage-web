package com.gbetton.ramonage.feature.location

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class DistancesTest {
    private val locations = mockk<CustomerLocationStore>()
    private val routes = mockk<RoadRoutes>()
    private val distances = Distances(locations, routes)

    private val camille = UUID.randomUUID()
    private val paul = UUID.randomUUID()
    private val ines = UUID.randomUUID()
    private val nowhere = UUID.randomUUID()
    private val annecy = Coordinates(45.9, 6.12)
    private val seynod = Coordinates(45.86, 6.07)
    private val thones = Coordinates(45.88, 6.32)
    private val toSeynod = Route(meters = 9362.5, seconds = 1724.9)

    @Test
    fun `never waits forever for a road that failed unexpectedly`() {
        every { locations.locationsOf(any()) } returns mapOf(camille to annecy, paul to seynod)
        every { routes.between(annecy, seynod) } throws IllegalStateException("unexpected") andThen toSeynod

        assertThrows<ExecutionException> { distances.from(camille, listOf(paul)) }
        assertEquals(listOf(paul to toSeynod), distances.from(camille, listOf(paul)))
    }

    @Test
    fun `asks at most 4 roads at a time`() {
        val others = List(10) { UUID.randomUUID() }
        every { locations.locationsOf(any()) } returns
            (
                others.mapIndexed {
                    index,
                    other,
                    ->
                    other to Coordinates(45.0 + index, 6.0)
                } + (camille to annecy)
            ).toMap()
        val now = AtomicInteger()
        val most = AtomicInteger()
        every { routes.between(any(), any()) } answers {
            most.accumulateAndGet(now.incrementAndGet(), ::maxOf)
            Thread.sleep(50)
            now.decrementAndGet()
            toSeynod
        }

        assertEquals(others.map { it to toSeynod }, distances.from(camille, others))
        assertEquals(4, most.get())
    }

    @Test
    fun `waits for a road being measured rather than asking it again`() {
        every { locations.locationsOf(any()) } returns mapOf(camille to annecy, paul to seynod)
        val asked = CountDownLatch(1)
        every { routes.between(annecy, seynod) } answers {
            asked.countDown()
            Thread.sleep(200)
            toSeynod
        }

        val both =
            Executors.newVirtualThreadPerTaskExecutor().use { executor ->
                val first = executor.submit<List<Pair<UUID, Route?>>> { distances.from(camille, listOf(paul)) }
                asked.await(1, TimeUnit.SECONDS)
                val second = executor.submit<List<Pair<UUID, Route?>>> { distances.from(camille, listOf(paul)) }
                listOf(first.get(), second.get())
            }

        assertEquals(listOf(listOf(paul to toSeynod), listOf(paul to toSeynod)), both)
        verify(exactly = 1) { routes.between(annecy, seynod) }
    }

    @Test
    fun `measures the road to each other customer, in order, and none to an address not located`() {
        every { locations.locationsOf(any()) } returns mapOf(camille to annecy, paul to seynod, ines to annecy)
        every { routes.between(annecy, seynod) } returns toSeynod

        assertEquals(
            listOf(paul to toSeynod, nowhere to null, ines to Route(0.0, 0.0)),
            distances.from(camille, listOf(paul, nowhere, ines)),
        )
        verify { locations.locationsOf(listOf(paul, nowhere, ines, camille)) }
    }

    @Test
    fun `measures nothing when the customer's address is not located`() {
        every { locations.locationsOf(any()) } returns mapOf(paul to seynod)

        assertEquals(listOf(paul to null), distances.from(camille, listOf(paul)))
    }

    @Test
    fun `measures each road once, and gives none when the service does not answer`() {
        every { locations.locationsOf(any()) } returns mapOf(camille to annecy, paul to seynod, ines to thones)
        every { routes.between(annecy, seynod) } returns toSeynod
        every { routes.between(annecy, thones) } throws RouteServiceException(IllegalStateException("timeout"))

        distances.from(camille, listOf(paul, ines))
        val again = distances.from(camille, listOf(paul, ines))

        assertEquals(listOf(paul to toSeynod, ines to null), again)
        verify(exactly = 1) { routes.between(annecy, seynod) }
        verify(exactly = 2) { routes.between(annecy, thones) }
    }
}
