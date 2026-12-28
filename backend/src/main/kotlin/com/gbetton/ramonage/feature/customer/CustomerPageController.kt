package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.api.CustomerPagesApi
import com.gbetton.ramonage.api.model.CustomerPage
import com.gbetton.ramonage.api.model.NextAppointment
import com.gbetton.ramonage.feature.appointment.NextAppointments
import com.gbetton.ramonage.feature.appointment.toApi
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Clock

@RestController
@RequestMapping("/api")
class CustomerPageController(
    private val customers: CustomerBook,
    private val nextAppointments: NextAppointments,
) : CustomerPagesApi {
    // Replaced by the tests, to fix the time.
    internal var clock: Clock = Clock.systemUTC()

    override fun getCustomerPage(
        page: Int,
        search: String?,
        sharedEmail: Boolean,
    ): ResponseEntity<CustomerPage> {
        val found = customers.page(page, search, sharedEmail)
        // Only the customers of the page: never the next appointment of every customer at once.
        val next = nextAppointments.of(found.customers.map { it.id }, clock.instant())
        return ResponseEntity.ok(
            CustomerPage(
                customers = found.customers.map { it.toApi() },
                total = found.total,
                pageSize = CustomerBook.PAGE_SIZE,
                nextAppointments =
                    found.customers.mapNotNull { customer ->
                        next[customer.id]?.let { NextAppointment(customer.id, it.toApi()) }
                    },
                sharedEmailCount = found.sharedEmailCount,
            ),
        )
    }
}
