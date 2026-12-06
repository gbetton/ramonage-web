package com.gbetton.ramonage.feature.route

import org.hamcrest.Matchers.startsWith
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient

class MapTilesTest {
    private val builder = RestClient.builder().baseUrl("https://maps.example/wmts")
    private val wmts = MockRestServiceServer.bindTo(builder).build()
    private val tiles = MapTiles(builder.build())
    private val png = byteArrayOf(-119, 80, 78, 71)

    @Test
    fun `asks the Plan IGN tile at its zoom, row and column`() {
        wmts
            .expect(requestTo(startsWith("https://maps.example/wmts?")))
            .andExpect(queryParam("LAYER", "GEOGRAPHICALGRIDSYSTEMS.PLANIGNV2"))
            .andExpect(queryParam("TILEMATRIXSET", "PM"))
            .andExpect(queryParam("TILEMATRIX", "11"))
            .andExpect(queryParam("TILECOL", "1058"))
            .andExpect(queryParam("TILEROW", "726"))
            .andRespond(withSuccess(png, MediaType.IMAGE_PNG))

        assertArrayEquals(png, tiles.tile(11, 1058, 726))
        wmts.verify()
    }

    @Test
    fun `refuses a tile off the map, and tells when the service does not answer`() {
        assertThrows<InvalidTileException> { tiles.tile(20, 0, 0) }
        assertThrows<InvalidTileException> { tiles.tile(2, 4, 0) }
        assertThrows<InvalidTileException> { tiles.tile(2, 0, -1) }
        wmts.expect(requestTo(startsWith("https://maps.example/wmts?"))).andRespond(withStatus(HttpStatus.BAD_GATEWAY))

        assertThrows<MapServiceException> { tiles.tile(0, 0, 0) }
    }
}
