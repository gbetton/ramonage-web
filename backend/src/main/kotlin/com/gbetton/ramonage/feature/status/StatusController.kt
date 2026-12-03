package com.gbetton.ramonage.feature.status

import com.gbetton.ramonage.api.StatusApi
import com.gbetton.ramonage.api.model.Status
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.info.BuildProperties
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api")
class StatusController(
    private val buildProperties: ObjectProvider<BuildProperties>,
) : StatusApi {
    override fun getStatus(): ResponseEntity<Status> =
        ResponseEntity.ok(
            Status(
                status = Status.Status.UP,
                version = buildProperties.ifAvailable?.version ?: UNKNOWN_VERSION,
            ),
        )

    private companion object {
        const val UNKNOWN_VERSION = "unknown"
    }
}
