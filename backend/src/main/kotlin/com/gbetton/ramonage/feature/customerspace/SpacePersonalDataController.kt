package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.api.CustomerDataApi
import com.gbetton.ramonage.api.model.SpaceKeptAppointment
import com.gbetton.ramonage.api.model.SpaceKeptCallbackRequest
import com.gbetton.ramonage.api.model.SpaceKeptRequest
import com.gbetton.ramonage.api.model.SpacePersonalData
import com.gbetton.ramonage.feature.appointment.AppointmentBook
import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.appointmentrequest.AppointmentRequests
import com.gbetton.ramonage.feature.appointmentrequest.SentAppointmentRequest
import com.gbetton.ramonage.feature.auth.signedInCustomer
import com.gbetton.ramonage.feature.callback.CustomerCallbackRequests
import com.gbetton.ramonage.feature.callback.StoredCallbackRequest
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.toHeatingSystemTypes
import com.gbetton.ramonage.feature.customer.toInsertTypes
import com.gbetton.ramonage.feature.customeraccount.CustomerSignInDates
import com.gbetton.ramonage.feature.services.toApi
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.ZoneOffset

/**
 * The data kept about the signed-in customer, for their right of access: see [CustomerSpaceController]. The only answer
 * of the customer space with the notes of the administrators, who are told so where they write them.
 */
@RestController
@RequestMapping("/api")
class SpacePersonalDataController(
    private val customers: CustomerBook,
    private val appointments: AppointmentBook,
    private val requests: AppointmentRequests,
    private val callbacks: CustomerCallbackRequests,
    private val signIns: CustomerSignInDates,
) : CustomerDataApi {
    override fun getSpacePersonalData(): ResponseEntity<SpacePersonalData> {
        // Every request that reaches this controller is signed in, checked by RouteAccess.
        val id = checkNotNull(signedInCustomer()).customerId
        val customer = customers.find(id).fields
        return ResponseEntity.ok(
            SpacePersonalData(
                firstName = customer.firstName,
                lastName = customer.lastName,
                phone = customer.phone,
                email = customer.email,
                address = customer.address,
                inserts = customer.inserts.toInsertTypes(),
                fluePipe = customer.fluePipe,
                heatingSystems = customer.heatingSystems.toHeatingSystemTypes(),
                notes = customer.notes,
                appointments = appointments.ofCustomer(id).map { it.toKept() },
                appointmentRequests = requests.sentBy(id).map { it.toKept() },
                callbackRequests = callbacks.of(id).map { it.toKept() },
                lastSignInAt = signIns.lastSignIn(id)?.atOffset(ZoneOffset.UTC),
            ),
        )
    }
}

private fun StoredAppointment.toKept() =
    SpaceKeptAppointment(
        startsAt = fields.startsAt.atOffset(ZoneOffset.UTC),
        endsAt = fields.endsAt.atOffset(ZoneOffset.UTC),
        services = fields.services.toApi(),
        notes = fields.notes,
    )

private fun SentAppointmentRequest.toKept() =
    SpaceKeptRequest(
        sentAt = sentAt.atOffset(ZoneOffset.UTC),
        state = SpaceKeptRequest.State.forValue(stored.state.value),
        services = stored.request.services.toApi(),
        slots = stored.request.slots.map { it.atOffset(ZoneOffset.UTC) },
        message = stored.request.message,
    )

private fun StoredCallbackRequest.toKept() =
    SpaceKeptCallbackRequest(
        sentAt = sentAt.atOffset(ZoneOffset.UTC),
        services = request.services.toApi(),
        inserts = request.inserts.toInsertTypes(),
        lastName = request.lastName,
        firstName = request.firstName,
        phone = request.phone,
        town = request.town,
    )
