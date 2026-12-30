package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.common.Insert
import java.util.concurrent.atomic.AtomicInteger

/**
 * A made-up customer with every field filled in, valid and in its stored form: tests change only what matters to them
 * with copy(), so that a new field is added here alone.
 */
val camilleFields =
    CustomerFields(
        firstName = "Camille",
        lastName = "Durand",
        phone = "06 12 34 56 78",
        email = "camille.durand@example.com",
        address = "12 Rue des Lilas 74000 Annecy",
        notes = "Chien dans le jardin.",
        inserts = setOf(Insert.WOOD),
        fluePipe = true,
        heatingSystems = setOf(HeatingSystem.WOOD_STOVE, HeatingSystem.INSERT),
    )

private val phonesGiven = AtomicInteger()

/** A made-up phone number, another one at each call: a number belongs to a single customer. */
fun anotherPhone(): String =
    phonesGiven.incrementAndGet().let { "07 00 %02d %02d %02d".format(it / 10_000, it / 100 % 100, it % 100) }
