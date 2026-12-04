package com.gbetton.ramonage.feature.instance

import com.gbetton.ramonage.api.InstanceApi
import com.gbetton.ramonage.api.model.Instance
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import com.gbetton.ramonage.api.model.InstanceId as ApiInstanceId

@RestController
@RequestMapping("/api")
class InstanceController(
    private val instance: InstanceProperties,
) : InstanceApi {
    override fun getInstance(): ResponseEntity<Instance> =
        ResponseEntity.ok(
            Instance(
                id =
                    when (instance.id) {
                        InstanceId.TEST -> ApiInstanceId.TEST
                        InstanceId.PRODUCTION -> ApiInstanceId.PRODUCTION
                    },
            ),
        )
}
