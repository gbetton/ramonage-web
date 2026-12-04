package com.gbetton.ramonage

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication

@SpringBootApplication
@ConfigurationPropertiesScan
class RamonageApplication

// The spread copies the command-line arguments once, at startup: no performance concern.
@Suppress("SpreadOperator")
fun main(args: Array<String>) {
    runApplication<RamonageApplication>(*args)
}
