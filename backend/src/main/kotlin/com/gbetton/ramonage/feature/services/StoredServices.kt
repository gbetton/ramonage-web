package com.gbetton.ramonage.feature.services

import java.sql.ResultSet

/** The services as a `TEXT[]` column keeps them, always in the same order. */
fun Set<ServiceKind>.stored(): Array<String> = sorted().map { it.value }.toTypedArray()

/** The services of a `TEXT[]` [column] that is never null. */
fun ResultSet.getServices(column: String): Set<ServiceKind> =
    (getArray(column).array as Array<*>).mapTo(mutableSetOf()) { ServiceKind.of(it as String) }
