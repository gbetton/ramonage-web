package com.gbetton.ramonage.feature.absence

import com.gbetton.ramonage.api.AbsencesApi
import com.gbetton.ramonage.api.model.Absence
import com.gbetton.ramonage.api.model.AbsenceDetails
import com.gbetton.ramonage.feature.auth.signedInAdmin
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDate
import java.util.UUID

@RestController
@RequestMapping("/api")
class AbsenceController(
    private val absences: AbsenceBook,
) : AbsencesApi {
    override fun listAbsences(
        from: LocalDate,
        to: LocalDate?,
    ): ResponseEntity<List<Absence>> = ResponseEntity.ok(absences.between(from, to).map { it.toApi() })

    override fun createAbsence(absenceDetails: AbsenceDetails): ResponseEntity<Absence> =
        ResponseEntity
            .status(HttpStatus.CREATED)
            .body(absences.create(absenceDetails.toInput(), currentEmail()).toApi())

    override fun updateAbsence(
        id: UUID,
        absenceDetails: AbsenceDetails,
    ): ResponseEntity<Absence> =
        ResponseEntity.ok(absences.update(id, absenceDetails.toInput(), currentEmail()).toApi())

    override fun deleteAbsence(id: UUID): ResponseEntity<Unit> {
        absences.delete(id)
        return ResponseEntity.noContent().build()
    }

    @ExceptionHandler(InvalidAbsenceException::class)
    fun invalid(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()

    @ExceptionHandler(UnknownAbsenceException::class)
    fun notFound(): ResponseEntity<Unit> = ResponseEntity.notFound().build()

    // Every request that reaches this controller is signed in, checked by SecurityConfig.
    private fun currentEmail(): String = checkNotNull(signedInAdmin()?.email)
}

private fun AbsenceDetails.toInput() = AbsenceInput(date = date, start = start, end = end, text = text)

private fun StoredAbsence.toApi() =
    Absence(
        id = id,
        date = fields.date,
        start = fields.slot?.start?.toString(),
        end = fields.slot?.end?.toString(),
        text = fields.text,
    )
