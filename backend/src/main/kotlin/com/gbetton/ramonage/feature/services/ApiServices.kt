package com.gbetton.ramonage.feature.services

import com.gbetton.ramonage.api.model.ServiceKind as ApiServiceKind

/** The services as the API gives them, always in the same order. */
fun Set<ServiceKind>.toApi(): Set<ApiServiceKind> = sorted().mapTo(mutableSetOf()) { ApiServiceKind.forValue(it.value) }

/** The services that the API received. */
fun Collection<ApiServiceKind>.toServices(): Set<ServiceKind> = mapTo(mutableSetOf()) { ServiceKind.of(it.value) }
