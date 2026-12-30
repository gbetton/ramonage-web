package com.gbetton.ramonage.feature.callback

import com.gbetton.ramonage.api.CallbackApi
import com.gbetton.ramonage.api.model.CallbackRequestChange
import com.gbetton.ramonage.api.model.CallbackRequestPage
import com.gbetton.ramonage.api.model.Customer
import com.gbetton.ramonage.api.model.CustomerDetails
import com.gbetton.ramonage.api.model.CustomerName
import com.gbetton.ramonage.api.model.InsertType
import com.gbetton.ramonage.api.model.ReceivedCallbackRequest
import com.gbetton.ramonage.common.FrenchPhone
import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.auth.signedInAdmin
import com.gbetton.ramonage.feature.customer.toApi
import com.gbetton.ramonage.feature.customer.toInput
import com.gbetton.ramonage.feature.services.ServiceKind
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.ZoneOffset
import java.util.UUID
import com.gbetton.ramonage.api.model.CallbackRequest as ApiCallbackRequest
import com.gbetton.ramonage.api.model.ServiceKind as ApiServiceKind

@RestController
@RequestMapping("/api")
class CallbackController(
    private val store: CallbackRequestStore,
    private val requests: CallbackRequests,
    private val customers: CallbackCustomers,
) : CallbackApi {
    /**
     * For the visitors. The generated interface checks the services, and the lengths before the spaces around are
     * removed.
     */
    override fun requestCallback(callbackRequest: ApiCallbackRequest): ResponseEntity<Unit> {
        val request =
            CallbackRequest(
                services = callbackRequest.services.mapTo(mutableSetOf()) { ServiceKind.of(it.value) },
                inserts = callbackRequest.inserts.orEmpty().mapTo(mutableSetOf()) { Insert.of(it.value) },
                lastName = callbackRequest.lastName.trim(),
                firstName = callbackRequest.firstName.trim(),
                phone = callbackRequest.phone.trim(),
                town = callbackRequest.town.trim(),
            )
        val blank = listOf(request.lastName, request.firstName, request.town).any { it.isEmpty() }
        val insertsWithoutSweeping = request.inserts.isNotEmpty() && ServiceKind.CHIMNEY_SWEEPING !in request.services
        if (blank || insertsWithoutSweeping || !FrenchPhone.isValid(request.phone)) {
            return ResponseEntity.badRequest().build()
        }
        requests.send(request)
        return ResponseEntity.noContent().build()
    }

    /** For the administrators, checked by RouteAccess. */
    override fun listCallbackRequests(): ResponseEntity<List<ReceivedCallbackRequest>> =
        ResponseEntity.ok(store.findAll().map { it.toApi() })

    /** For the administrators, checked by RouteAccess. The generated interface checks the page and the search. */
    override fun getCallbackRequestPage(
        page: Int,
        search: String?,
    ): ResponseEntity<CallbackRequestPage> {
        // In Long: the offset of the last pages would overflow an Int.
        val found = store.findPage(search?.takeIf { it.isNotBlank() }, (page - 1L) * PAGE_SIZE, PAGE_SIZE)
        return ResponseEntity.ok(
            CallbackRequestPage(
                requests = found.requests.map { it.toApi() },
                total = found.total,
                toHandle = found.toHandle,
                pageSize = PAGE_SIZE,
            ),
        )
    }

    /** For the administrators, checked by RouteAccess. */
    override fun changeCallbackRequest(
        id: UUID,
        callbackRequestChange: CallbackRequestChange,
    ): ResponseEntity<Unit> =
        if (store.setHandled(id, callbackRequestChange.handled)) {
            ResponseEntity.noContent().build()
        } else {
            ResponseEntity.notFound().build()
        }

    /** For the administrators, checked by RouteAccess. */
    override fun createCustomerFromCallbackRequest(
        id: UUID,
        customerDetails: CustomerDetails,
    ): ResponseEntity<Customer> {
        val by = checkNotNull(signedInAdmin()?.email)
        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(customers.create(id, customerDetails.toInput(), by).toApi())
    }

    private companion object {
        const val PAGE_SIZE = 10
    }
}

private fun StoredCallbackRequest.toApi() =
    ReceivedCallbackRequest(
        id = id,
        services = request.services.sorted().map { ApiServiceKind.forValue(it.value) },
        inserts = request.inserts.sorted().map { InsertType.forValue(it.value) },
        lastName = request.lastName,
        firstName = request.firstName,
        phone = request.phone,
        town = request.town,
        sentAt = sentAt.atOffset(ZoneOffset.UTC),
        handledAt = handledAt?.atOffset(ZoneOffset.UTC),
        customerId = customerId,
        phoneCustomer = phoneCustomer?.let { CustomerName(it.id, it.lastName, it.firstName) },
    )
