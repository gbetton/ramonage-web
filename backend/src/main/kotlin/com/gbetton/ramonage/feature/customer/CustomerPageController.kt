package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.api.CustomerPagesApi
import com.gbetton.ramonage.api.model.CustomerPage
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api")
class CustomerPageController(
    private val customers: CustomerBook,
) : CustomerPagesApi {
    override fun getCustomerPage(
        page: Int,
        search: String?,
    ): ResponseEntity<CustomerPage> {
        val found = customers.page(page, search)
        return ResponseEntity.ok(CustomerPage(found.customers.map { it.toApi() }, found.total, CustomerBook.PAGE_SIZE))
    }
}
