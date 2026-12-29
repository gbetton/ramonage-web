package com.gbetton.ramonage.feature.address

import com.gbetton.ramonage.api.AddressesApi
import com.gbetton.ramonage.api.model.AddressSuggestion
import com.gbetton.ramonage.api.model.TownSuggestion
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api")
class AddressController(
    private val addresses: AddressSearch,
) : AddressesApi {
    override fun suggestAddresses(q: String): ResponseEntity<List<AddressSuggestion>> =
        ResponseEntity.ok(
            addresses.suggest(q).map {
                AddressSuggestion(label = it.label, street = it.street, postcode = it.postcode, city = it.city)
            },
        )

    override fun suggestTowns(q: String): ResponseEntity<List<TownSuggestion>> =
        ResponseEntity.ok(
            addresses.suggestTowns(q).map {
                TownSuggestion(label = it.label, name = it.name, department = it.department)
            },
        )
}
