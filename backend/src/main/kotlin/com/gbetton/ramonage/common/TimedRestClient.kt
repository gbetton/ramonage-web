package com.gbetton.ramonage.common

import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.web.client.RestClient
import java.net.URI
import java.net.http.HttpClient
import java.time.Duration

/** A client of the service at [url], which gives up connecting or waiting for an answer after [timeout]. */
fun timedRestClient(
    url: URI,
    timeout: Duration,
): RestClient {
    val http = HttpClient.newBuilder().connectTimeout(timeout).build()
    return RestClient
        .builder()
        .baseUrl(url.toString())
        .requestFactory(JdkClientHttpRequestFactory(http).apply { setReadTimeout(timeout) })
        .build()
}
