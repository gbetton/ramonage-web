package com.gbetton.ramonage.feature.appointment

import com.gbetton.ramonage.api.AppointmentsApi
import com.gbetton.ramonage.api.model.Appointment
import com.gbetton.ramonage.api.model.AppointmentDetails
import com.gbetton.ramonage.api.model.CustomerAppointmentDates
import com.gbetton.ramonage.feature.auth.signedInAdmin
import com.gbetton.ramonage.feature.customer.UnknownCustomerException
import com.gbetton.ramonage.feature.services.toApi
import com.gbetton.ramonage.feature.services.toServices
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID
import com.gbetton.ramonage.api.model.AppointmentCustomer as ApiCustomer
import com.gbetton.ramonage.api.model.AppointmentDate as ApiDate

@RestController
@RequestMapping("/api")
class AppointmentController(
    private val appointments: AppointmentBook,
) : AppointmentsApi {
    override fun listAppointments(
        from: OffsetDateTime,
        to: OffsetDateTime,
    ): ResponseEntity<List<Appointment>> =
        ResponseEntity.ok(appointments.between(from.toInstant(), to.toInstant()).map { it.toApi() })

    override fun listCustomerAppointments(id: UUID): ResponseEntity<List<Appointment>> =
        ResponseEntity.ok(appointments.ofCustomer(id).map { it.toApi() })

    override fun getCustomerAppointmentDates(id: UUID): ResponseEntity<CustomerAppointmentDates> {
        val dates = appointments.datesOf(id)
        return ResponseEntity.ok(
            CustomerAppointmentDates(
                next = dates.next?.toApi(),
                last = dates.last?.toApi(),
                planned = dates.planned?.toApi(),
            ),
        )
    }

    override fun createAppointment(appointmentDetails: AppointmentDetails): ResponseEntity<Appointment> =
        ResponseEntity
            .status(HttpStatus.CREATED)
            .body(appointments.create(appointmentDetails.toInput(), currentEmail()).toApi())

    override fun updateAppointment(
        id: UUID,
        appointmentDetails: AppointmentDetails,
    ): ResponseEntity<Appointment> =
        ResponseEntity.ok(appointments.update(id, appointmentDetails.toInput(), currentEmail()).toApi())

    override fun deleteAppointment(id: UUID): ResponseEntity<Unit> {
        appointments.delete(id, currentEmail())
        return ResponseEntity.noContent().build()
    }

    // The customer deleted between the check and the write breaks the foreign key: the same answer as no customer.
    @ExceptionHandler(InvalidAppointmentException::class, DataIntegrityViolationException::class)
    fun invalid(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()

    @ExceptionHandler(AppointmentConflictException::class)
    fun conflict(): ResponseEntity<Unit> = ResponseEntity.status(HttpStatus.CONFLICT).build()

    @ExceptionHandler(UnknownAppointmentException::class, UnknownCustomerException::class)
    fun notFound(): ResponseEntity<Unit> = ResponseEntity.notFound().build()

    // Every request that reaches this controller is signed in, checked by SecurityConfig.
    private fun currentEmail(): String = checkNotNull(signedInAdmin()?.email)
}

private fun AppointmentDetails.toInput() =
    AppointmentInput(
        customerId = customerId,
        startsAt = startsAt.toInstant(),
        durationMinutes = durationMinutes,
        notes = notes,
        services = services?.toServices(),
    )

internal fun AppointmentDate.toApi() = ApiDate(id = id, startsAt = startsAt.atOffset(ZoneOffset.UTC))

/** The customer of an appointment, or of a request for one, as the API gives it. */
internal fun AppointmentCustomer.toApi() =
    ApiCustomer(
        id = id,
        firstName = firstName,
        lastName = lastName,
        phone = phone,
        address = address,
        hasEmail = hasEmail,
    )

/** The appointment as the API gives it. */
internal fun StoredAppointment.toApi() =
    Appointment(
        id = id,
        customer = customer.toApi(),
        startsAt = fields.startsAt.atOffset(ZoneOffset.UTC),
        durationMinutes = fields.durationMinutes,
        services = fields.services.toApi(),
        notes = fields.notes,
    )
