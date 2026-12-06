package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.location.Coordinates

/** A made-up departure for the tests. */
val departure = Coordinates(45.9, 6.12)

/** 100 addresses, as the seeder finds them: the first 60 in groups of 6, the others scattered. */
fun sampleAddresses(): List<FoundAddress> =
    List(SampleGeography.CUSTOMER_COUNT) { index ->
        FoundAddress(
            "${index + 1} Rue de l'Exemple 74000 Ville",
            Coordinates(departure.latitude + index / 1000.0, departure.longitude),
            SampleGeography.groupOf(index),
        )
    }
