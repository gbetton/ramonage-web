package com.gbetton.ramonage.feature.location

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.web.client.HttpClientErrorException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.Collections
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class DistancesTest {
    private val locations = mockk<CustomerLocationStore>()
    private val routes = mockk<RoadRoutes>()
    private val pace = RequestPace(Duration.ZERO)
    private val distances = Distances(locations, routes, pace)

    private val camille = UUID.randomUUID()
    private val paul = UUID.randomUUID()
    private val ines = UUID.randomUUID()
    private val nowhere = UUID.randomUUID()
    private val tooMany =
        RouteServiceException(
            HttpClientErrorException.create(
                HttpStatus.TOO_MANY_REQUESTS,
                "Too Many Requests",
                HttpHeaders.EMPTY,
                ByteArray(0),
                null,
            ),
        )

    @AfterEach
    fun stop() = pace.close()

    @Test
    fun `puts beyond the limit the others farther as the crow flies, without asking their road`() {
        every { locations.locationsOf(any()) } returns mapOf(camille to annecy, paul to seynod, ines to thones)

        assertEquals(
            setOf(ines),
            distances.farAsTheCrowFlies(camille, listOf(paul, ines, nowhere), RoadLimit.Meters(10_000)),
        )
        verify(exactly = 0) { routes.between(any(), any()) }
    }

    @Test
    fun `puts nobody beyond the limit from a customer not located`() {
        every { locations.locationsOf(any()) } returns mapOf(ines to thones)

        assertEquals(emptySet<UUID>(), distances.farAsTheCrowFlies(camille, listOf(ines), RoadLimit.Meters(1)))
    }

    @Test
    fun `puts beyond the limit the others farther by the road, and measures only those near as the crow flies`() {
        every { locations.locationsOf(any()) } returns mapOf(camille to annecy, paul to seynod, ines to thones)
        every { routes.between(annecy, seynod) } returns toSeynod
        val others = listOf(paul, ines, nowhere)

        // 5.9 km as the crow flies and 9.4 km by the road to Seynod, 15.7 km as the crow flies to Thônes.
        assertEquals(setOf(ines), distances.beyond(camille, others, RoadLimit.Meters(10_000)))
        assertEquals(setOf(paul, ines), distances.beyond(camille, others, RoadLimit.Meters(9_000)))
        verify(exactly = 0) { routes.between(annecy, thones) }
    }

    @Test
    fun `puts nobody beyond the limit in doubt`() {
        every { locations.locationsOf(any()) } returns mapOf(camille to annecy, paul to seynod)
        every { routes.between(annecy, seynod) } throws RouteServiceException(IllegalStateException("timeout"))

        assertEquals(emptySet<UUID>(), distances.beyond(camille, listOf(paul, nowhere), RoadLimit.Meters(9_000)))
        assertEquals(emptySet<UUID>(), distances.beyond(nowhere, listOf(paul), RoadLimit.Meters(1)))
    }

    @Test
    fun `never waits forever for a road that failed unexpectedly`() {
        every { locations.locationsOf(any()) } returns mapOf(camille to annecy, paul to seynod)
        every { routes.between(annecy, seynod) } throws IllegalStateException("unexpected") andThen toSeynod

        assertThrows<ExecutionException> { distances.from(camille, listOf(paul)) }
        assertEquals(listOf(paul to toSeynod), distances.from(camille, listOf(paul)))
    }

    @Test
    fun `asks again a road refused for too many requests`() {
        every { locations.locationsOf(any()) } returns mapOf(camille to annecy, paul to seynod)
        every { routes.between(annecy, seynod) } throws tooMany andThen toSeynod

        assertEquals(listOf(paul to toSeynod), distances.from(camille, listOf(paul)))
        verify(exactly = 2) { routes.between(annecy, seynod) }
    }

    @Test
    fun `gives no road after three refusals for too many requests`() {
        every { locations.locationsOf(any()) } returns mapOf(camille to annecy, paul to seynod)
        every { routes.between(annecy, seynod) } throws tooMany

        assertEquals(listOf(paul to null), distances.from(camille, listOf(paul)))
        verify(exactly = 3) { routes.between(annecy, seynod) }
    }

    @Test
    fun `never asks again a road refused for another reason`() {
        every { locations.locationsOf(any()) } returns mapOf(camille to annecy, paul to seynod)
        every { routes.between(annecy, seynod) } throws RouteServiceException(IllegalStateException("timeout"))

        assertEquals(listOf(paul to null), distances.from(camille, listOf(paul)))
        verify(exactly = 1) { routes.between(annecy, seynod) }
    }

    @Test
    fun `measures sooner a road of a big batch asked for by a small one`() {
        val others = List(6) { UUID.randomUUID() }
        val places = others.mapIndexed { index, other -> other to Coordinates(45.0 + index, 6.0) }.toMap()
        every { locations.locationsOf(any()) } returns places + (camille to annecy)
        val asked = Collections.synchronizedList(mutableListOf<Coordinates>())
        every { routes.between(annecy, any()) } answers {
            asked += secondArg<Coordinates>()
            toSeynod
        }
        RequestPace(Duration.ofMillis(150)).use { slow ->
            val paced = Distances(locations, routes, slow)
            Executors.newVirtualThreadPerTaskExecutor().use { executor ->
                executor.submit { paced.from(camille, others) }
                Thread.sleep(50)
                executor.submit { paced.from(camille, listOf(others.last())) }
            }
        }

        assertTrue(asked.indexOf(places[others.last()]) <= 1, "asked in the order $asked")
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
        verify(exactly = 1) { routes.between(annecy, thones) }
    }

    @Test
    fun `asks again a road the service did not give only ten minutes later`() {
        val start = Instant.parse("2026-12-16T10:00:00Z")
        distances.clock = Clock.fixed(start, ZoneOffset.UTC)
        val toThones = Route(meters = 21000.0, seconds = 1500.0)
        every { routes.between(annecy, thones) } throws
            RouteServiceException(IllegalStateException("timeout")) andThen toThones

        assertEquals(listOf(null), distances.between(listOf(annecy to thones)))
        distances.clock = Clock.fixed(start.plus(Duration.ofMinutes(9)), ZoneOffset.UTC)
        assertEquals(listOf(null), distances.between(listOf(annecy to thones)))
        distances.clock = Clock.fixed(start.plus(Duration.ofMinutes(10)), ZoneOffset.UTC)
        assertEquals(listOf(toThones), distances.between(listOf(annecy to thones)))
        verify(exactly = 2) { routes.between(annecy, thones) }
    }

    @Test
    fun `measures the road of each way, in order, none between the same place`() {
        every { routes.between(annecy, seynod) } returns toSeynod
        every { routes.between(seynod, thones) } throws RouteServiceException(IllegalStateException("timeout"))

        assertEquals(
            listOf(toSeynod, null, Route(0.0, 0.0)),
            distances.between(listOf(annecy to seynod, seynod to thones, annecy to annecy)),
        )
    }
}
