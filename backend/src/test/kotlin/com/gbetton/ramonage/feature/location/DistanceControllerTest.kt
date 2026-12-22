package com.gbetton.ramonage.feature.location

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.util.UUID

@WebMvcTest(DistanceController::class)
@WithAppSecurity
class DistanceControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockkBean
    private lateinit var distances: Distances

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }
    private val camille = UUID.fromString("11111111-1111-4111-8111-111111111111")
    private val paul = UUID.fromString("22222222-2222-4222-8222-222222222222")
    private val ines = UUID.fromString("33333333-3333-4333-8333-333333333333")

    @Test
    fun `gives the road to each customer asked, in meters and seconds`() {
        every { distances.from(camille, listOf(paul, ines)) } returns
            listOf(paul to Route(meters = 9362.5, seconds = 1724.4), ines to null)

        mockMvc
            .get("/api/customers/$camille/distances") {
                with(admin)
                param("to", paul.toString(), ines.toString())
            }.andExpect {
                status { isOk() }
                content {
                    json(
                        """
                        [{"customerId": "$paul", "meters": 9363, "seconds": 1724}, {"customerId": "$ines"}]
                        """.trimIndent(),
                        JsonCompareMode.STRICT,
                    )
                }
            }
    }

    @Test
    fun `answers as far the customers beyond the road wanted, measuring only the others`() {
        every { distances.farAsTheCrowFlies(camille, listOf(paul, ines), RoadLimit.Meters(10_000)) } returns setOf(ines)
        every { distances.from(camille, listOf(paul)) } returns listOf(paul to Route(meters = 9362.5, seconds = 1724.4))

        mockMvc
            .get("/api/customers/$camille/distances") {
                with(admin)
                param("to", paul.toString(), ines.toString())
                param("withinMeters", "10000")
            }.andExpect {
                status { isOk() }
                content {
                    json(
                        """
                        [{"customerId": "$paul", "meters": 9363, "seconds": 1724}, {"customerId": "$ines", "far": true}]
                        """.trimIndent(),
                        JsonCompareMode.STRICT,
                    )
                }
            }
    }

    @Test
    fun `answers as far the customers beyond the drive wanted`() {
        every { distances.farAsTheCrowFlies(camille, listOf(paul), RoadLimit.Seconds(900)) } returns setOf(paul)
        every { distances.from(camille, emptyList()) } returns emptyList()

        mockMvc
            .get("/api/customers/$camille/distances") {
                with(admin)
                param("to", paul.toString())
                param("withinSeconds", "900")
            }.andExpect {
                status { isOk() }
                content { json("""[{"customerId": "$paul", "far": true}]""", JsonCompareMode.STRICT) }
            }
    }

    @Test
    fun `refuses a road and a drive wanted at once`() {
        mockMvc
            .get("/api/customers/$camille/distances") {
                with(admin)
                param("to", paul.toString())
                param("withinMeters", "10000")
                param("withinSeconds", "900")
            }.andExpect { status { isBadRequest() } }
    }

    @Test
    fun `refuses more than 50 customers`() {
        mockMvc
            .get("/api/customers/$camille/distances") {
                with(admin)
                param("to", *Array(51) { UUID.randomUUID().toString() })
            }.andExpect { status { isBadRequest() } }
    }

    @Test
    fun `needs to be signed in`() {
        mockMvc
            .get("/api/customers/$camille/distances") { param("to", paul.toString()) }
            .andExpect { status { isUnauthorized() } }
    }
}
